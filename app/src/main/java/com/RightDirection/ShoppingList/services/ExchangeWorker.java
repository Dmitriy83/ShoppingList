package com.RightDirection.ShoppingList.services;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.activities.MainActivity;
import com.RightDirection.ShoppingList.enums.EXTRAS_KEYS;
import com.RightDirection.ShoppingList.models.FirebaseShoppingList;
import com.RightDirection.ShoppingList.models.ShoppingList;
import com.RightDirection.ShoppingList.models.User;
import com.RightDirection.ShoppingList.models.UserData;
import com.RightDirection.ShoppingList.utils.FirebaseObservables;
import com.RightDirection.ShoppingList.utils.FirebaseUtil;
import com.RightDirection.ShoppingList.utils.Utils;
import com.google.firebase.auth.FirebaseAuth;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.reactivex.Observable;
import io.reactivex.functions.Function3;

import static com.RightDirection.ShoppingList.utils.AppLifecycleHandler.isApplicationInForeground;

public class ExchangeWorker extends Worker {

    private static final String TAG = "ExchangeWorker";
    private static final String PERIODIC_WORK_NAME = "EXCHANGE_PERIODIC_WORK";
    private static final String IMMEDIATE_WORK_NAME = "EXCHANGE_IMMEDIATE_WORK";
    private static final String NOTIFICATION_CHANNEL_ID = "notification_channel_id_01";
    private static final int NOTIFICATION_ID_LISTS = 1;
    private static final int NOTIFICATION_ID_UNKNOWN_USER = 2;
    private static final Object SYNC_LOCK = new Object();

    public ExchangeWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    public static void schedulePeriodicExchange(Context context) {
        if (context == null) return;
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ExchangeWorker.class, 1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    public static void cancelPeriodicExchange(Context context) {
        if (context == null) return;
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(PERIODIC_WORK_NAME);
    }

    public static void triggerImmediateExchange(Context context, boolean notifySourceActivity) {
        if (context == null) return;
        Data inputData = new Data.Builder()
                .putBoolean(EXTRAS_KEYS.NOTIFY_SOURCE_ACTIVITY.getValue(), notifySourceActivity)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ExchangeWorker.class)
                .setInputData(inputData)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(IMMEDIATE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request);
    }

    @NonNull
    @Override
    public Result doWork() {
        synchronized (SYNC_LOCK) {
            return runSync();
        }
    }

    private Result runSync() {
        Context context = getApplicationContext();
        boolean notifySourceActivity = getInputData().getBoolean(
                EXTRAS_KEYS.NOTIFY_SOURCE_ACTIVITY.getValue(), false);

        if (isStopped() || FirebaseAuth.getInstance().getCurrentUser() == null) {
            return Result.success();
        }

        try {
            UserData userData = Observable.zip(
                    FirebaseObservables.shoppingListsObservable(),
                    FirebaseObservables.friendsObservable(),
                    FirebaseObservables.blackListsObservable(),
                    new Function3<ArrayList<FirebaseShoppingList>, ArrayList<User>, ArrayList<User>, UserData>() {
                        @Override
                        public UserData apply(ArrayList<FirebaseShoppingList> shoppingLists,
                                              ArrayList<User> friends,
                                              ArrayList<User> blackList) {
                            return new UserData(shoppingLists, friends, blackList);
                        }
                    })
                    .timeout(Utils.TIMEOUT, TimeUnit.MILLISECONDS)
                    .blockingFirst();

            if (userData == null || isStopped()) {
                return Result.success();
            }

            ArrayList<ShoppingList> loadedShoppingLists = new ArrayList<>();
            ArrayList<User> unknownUsers = new ArrayList<>();

            ArrayList<FirebaseShoppingList> fbShoppingLists = userData.getShoppingLists();
            for (FirebaseShoppingList fbList : fbShoppingLists) {
                if (isStopped()) break;
                if (fbList == null || fbList.getId() == null) continue;

                try {
                    User author = fbList.getAuthor();
                    if (author == null || author.getUid() == null) continue;

                    // Проверяем, что идентификатор узла соответствует автору (защита от подмены author)
                    if (!fbList.getId().startsWith(author.getUid() + "_")) {
                        Log.w(TAG, "Ignoring shopping list with mismatched author/id: " + fbList.getId());
                        continue;
                    }

                    if (isAuthorInList(userData.getBlackList(), author)) {
                        FirebaseUtil.removeCurrentUserShoppingListsFromFirebase(
                                new ArrayList<>(Collections.singletonList(fbList)));
                        continue;
                    }

                    if (!isAuthorInList(userData.getFriends(), author)) {
                        if (!isAuthorInList(unknownUsers, author)) {
                            unknownUsers.add(author);
                        }
                        continue;
                    }

                    if (fbList.getContent() == null || fbList.getName() == null) {
                        Log.w(TAG, "Skipping malformed shopping list: " + fbList.getId());
                        FirebaseUtil.removeCurrentUserShoppingListsFromFirebase(
                                new ArrayList<>(Collections.singletonList(fbList)));
                        continue;
                    }

                    String authorName = author.getName() != null ? author.getName() : "";
                    String authorInfo = " " + context.getString(R.string.from) + " " + authorName;
                    Calendar calendar = Calendar.getInstance();
                    DateFormat dateFormat = android.text.format.DateFormat.getDateFormat(context);
                    String newListName = fbList.getName()
                            + authorInfo
                            + ", " + dateFormat.format(calendar.getTime());

                    ShoppingList newShoppingList = new ShoppingList(Utils.EMPTY_ID, newListName);
                    newShoppingList.loadProductsFromString(context, fbList.getContent());
                    newShoppingList.addToDB(context);
                    loadedShoppingLists.add(newShoppingList);
                    // Удаляем сразу после успешного сохранения, чтобы сбой на следующем списке не привел к дублям
                    FirebaseUtil.removeCurrentUserShoppingListsFromFirebase(
                            new ArrayList<>(Collections.singletonList(fbList)));
                } catch (Exception itemEx) {
                    Log.e(TAG, "Failed to import shopping list " + fbList.getId(), itemEx);
                }
            }

            if (loadedShoppingLists.size() > 0) {
                if (!isApplicationInForeground()) {
                    postNotification(context, NOTIFICATION_ID_LISTS,
                            context.getString(R.string.received_new_shopping_lists_summary),
                            getLoadedShoppingListsNamesString(context, loadedShoppingLists));
                } else {
                    sendUpdateMainActivityBroadcast(context, loadedShoppingLists);
                }
            } else if (unknownUsers.size() == 0) {
                sendNotificationBroadcast(context, notifySourceActivity,
                        context.getString(R.string.no_shopping_for_loading));
            }

            if (!isApplicationInForeground()) {
                if (unknownUsers.size() > 0) {
                    postNotification(context, NOTIFICATION_ID_UNKNOWN_USER,
                            context.getString(R.string.message_from_user_not_in_friends),
                            context.getString(R.string.message_from_user_not_in_friends));
                }
            } else if (unknownUsers.size() > 0) {
                sendAddUserToFriendsBroadcast(context, unknownUsers);
            }

            return Result.success();
        } catch (Throwable e) {
            Throwable cause = (e.getCause() != null) ? e.getCause() : e;
            if (cause instanceof TimeoutException) {
                Log.d(TAG, "TimeoutException");
                sendNotificationBroadcast(context, notifySourceActivity,
                        context.getString(R.string.connection_timeout_exceeded));
            } else {
                Log.e(TAG, "Exchange failed", e);
                sendNotificationBroadcast(context, notifySourceActivity,
                        context.getString(R.string.connection_failed));
            }
            return Result.success();
        }
    }

    private boolean isAuthorInList(ArrayList<User> list, User author) {
        if (list == null || author == null || author.getUid() == null) return false;
        for (User user : list) {
            if (user != null && author.getUid().equals(user.getUid())) {
                return true;
            }
        }
        return false;
    }

    private void postNotification(Context context, int notificationId, String notificationSummary, String notificationText) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent resultIntent = new Intent(context, MainActivity.class);
        TaskStackBuilder stackBuilder = TaskStackBuilder.create(context);
        stackBuilder.addParentStack(MainActivity.class);
        stackBuilder.addNextIntent(resultIntent);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent resultPendingIntent = stackBuilder.getPendingIntent(notificationId, flags);

        NotificationManager notificationManager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel notificationChannel = new NotificationChannel(
                    NOTIFICATION_CHANNEL_ID, "JustBuyingNotifications", NotificationManager.IMPORTANCE_DEFAULT);
            notificationChannel.setDescription("Channel description");
            notificationChannel.enableLights(true);
            notificationChannel.setLightColor(Color.RED);
            notificationChannel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            notificationChannel.enableVibration(true);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(notificationChannel);
            }
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID);
        builder.setStyle(new NotificationCompat.BigTextStyle(builder)
                .bigText(notificationText)
                .setSummaryText(notificationSummary));
        builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.app_name))
                .setAutoCancel(true)
                .setContentText(notificationSummary)
                .setContentIntent(resultPendingIntent);
        if (notificationManager != null) {
            notificationManager.notify(notificationId, builder.build());
        }
    }

    private String getLoadedShoppingListsNamesString(Context context, ArrayList<ShoppingList> loadedShoppingLists) {
        StringBuilder msgBuilder = new StringBuilder();
        msgBuilder.append(context.getString(R.string.received_new_shopping_lists)).append("\n");
        for (ShoppingList list : loadedShoppingLists) {
            msgBuilder.append(list.getName()).append(",\n");
        }
        String msg = msgBuilder.toString();
        return msg.substring(0, msg.length() - 2);
    }

    private void sendUpdateMainActivityBroadcast(Context context, ArrayList<ShoppingList> loadedShoppingLists) {
        Intent intent = new Intent(Utils.ACTION_UPDATE_MAIN_ACTIVITY);
        intent.setPackage(context.getPackageName());
        intent.putParcelableArrayListExtra(EXTRAS_KEYS.SHOPPING_LISTS.getValue(), loadedShoppingLists);
        context.sendBroadcast(intent);
    }

    private void sendNotificationBroadcast(Context context, boolean notifySourceActivity, String notification) {
        if (!notifySourceActivity) return;
        Intent intent = new Intent(Utils.ACTION_NOTIFICATION);
        intent.setPackage(context.getPackageName());
        intent.putExtra(EXTRAS_KEYS.NOTIFICATION.getValue(), notification);
        context.sendBroadcast(intent);
    }

    private void sendAddUserToFriendsBroadcast(Context context, ArrayList<User> authors) {
        Intent intent = new Intent(Utils.ACTION_ADD_USER_TO_FRIENDS);
        intent.setPackage(context.getPackageName());
        intent.putExtra(EXTRAS_KEYS.AUTHORS.getValue(), authors);
        context.sendBroadcast(intent);
    }
}
