package com.RightDirection.ShoppingList.utils;

import android.content.Context;
import androidx.annotation.NonNull;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.models.FirebaseShoppingList;
import com.RightDirection.ShoppingList.models.ShoppingList;
import com.RightDirection.ShoppingList.models.User;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.ObservableOnSubscribe;

public class FirebaseObservables {
    public static Observable<ArrayList<User>> friendsObservable() {
        return Observable.create(new ObservableOnSubscribe<ArrayList<User>>() {
            @Override
            public void subscribe(ObservableEmitter<ArrayList<User>> emitter) {
                addFBListenerToReceiveFriends(emitter);
            }
        });
    }

    public static Observable<ArrayList<User>> blackListsObservable() {
        return Observable.create(new ObservableOnSubscribe<ArrayList<User>>() {
            @Override
            public void subscribe(ObservableEmitter<ArrayList<User>> emitter) {
                addFBListenerToReceiveBlackList(emitter);
            }
        });
    }

    public static Observable<ArrayList<FirebaseShoppingList>> shoppingListsObservable() {
        return Observable.create(new ObservableOnSubscribe<ArrayList<FirebaseShoppingList>>() {
            @Override
            public void subscribe(ObservableEmitter<ArrayList<FirebaseShoppingList>> emitter) {
                addFBListenerToReceiveShoppingLists(emitter);
            }
        });
    }

    private static void addFBListenerToReceiveFriends(final ObservableEmitter<ArrayList<User>> emitter) {
        final DatabaseReference friendsRef = FirebaseUtil.getFriendsRef();
        if (friendsRef == null) {
            emitter.tryOnError(new IllegalStateException("User not authenticated"));
            return;
        }

        final ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (!emitter.isDisposed()) {
                    emitter.onNext(receiveFriendsFromFirebase(dataSnapshot));
                    emitter.onComplete();
                }
            }

            @Override
            public void onCancelled(@NonNull final DatabaseError databaseError) {
                emitter.tryOnError(databaseError.toException());
            }
        };
        emitter.setCancellable(() -> friendsRef.removeEventListener(listener));
        friendsRef.addListenerForSingleValueEvent(listener);
    }

    private static void addFBListenerToReceiveBlackList(final ObservableEmitter<ArrayList<User>> emitter) {
        final DatabaseReference blackListRef = FirebaseUtil.getBlackListRef();
        if (blackListRef == null) {
            emitter.tryOnError(new IllegalStateException("User not authenticated"));
            return;
        }

        final ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (!emitter.isDisposed()) {
                    emitter.onNext(receiveBlackListFromFirebase(dataSnapshot));
                    emitter.onComplete();
                }
            }

            @Override
            public void onCancelled(@NonNull final DatabaseError databaseError) {
                emitter.tryOnError(databaseError.toException());
            }
        };
        emitter.setCancellable(() -> blackListRef.removeEventListener(listener));
        blackListRef.addListenerForSingleValueEvent(listener);
    }

    private static void addFBListenerToReceiveShoppingLists(final ObservableEmitter<ArrayList<FirebaseShoppingList>> emitter) {
        final DatabaseReference shoppingListsRef = FirebaseUtil.getShoppingListsRef();
        if (shoppingListsRef == null) {
            emitter.tryOnError(new IllegalStateException("User not authenticated"));
            return;
        }

        final ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (!emitter.isDisposed()) {
                    emitter.onNext(FirebaseUtil.getShoppingListsFromFB(dataSnapshot));
                    emitter.onComplete();
                }
            }

            @Override
            public void onCancelled(@NonNull final DatabaseError databaseError) {
                emitter.tryOnError(databaseError.toException());
            }
        };
        emitter.setCancellable(() -> shoppingListsRef.removeEventListener(listener));
        shoppingListsRef.addListenerForSingleValueEvent(listener);
    }

    private static ArrayList<User> receiveFriendsFromFirebase(DataSnapshot dataSnapshot) {
        return receiveUsersFromFirebase(dataSnapshot);
    }

    private static ArrayList<User> receiveBlackListFromFirebase(DataSnapshot dataSnapshot) {
        ArrayList<User> blackList = new ArrayList<>();
        for (DataSnapshot childDataSnapshot : dataSnapshot.getChildren()) {
            User user = childDataSnapshot.getValue(User.class);
            if (user != null) {
                user.setUid(childDataSnapshot.getKey());
                blackList.add(user);
            }
        }
        return blackList;
    }

    public static Observable<Boolean> addFriendsByEmailObservable(final String email) {
        return Observable.create(new ObservableOnSubscribe<Boolean>() {
            @Override
            public void subscribe(ObservableEmitter<Boolean> emitter) {
                addFBListenerToAddFriendsByEmail(emitter, email);
            }
        });
    }

    private static void addFBListenerToAddFriendsByEmail(final ObservableEmitter<Boolean> emitter, String email) {
        final Query fbRef = FirebaseUtil.getUsersRef().orderByChild(FirebaseUtil.EMAIL_KEY).equalTo(email);
        final ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (emitter.isDisposed()) return;
                DatabaseReference friendsRef = FirebaseUtil.getFriendsRef();
                if (friendsRef == null) {
                    emitter.tryOnError(new IllegalStateException("User not authenticated"));
                    return;
                }

                ArrayList<User> users = receiveUsersFromFirebase(dataSnapshot);
                if (users.isEmpty()) {
                    if (!emitter.isDisposed()) {
                        emitter.onNext(false);
                        emitter.onComplete();
                    }
                    return;
                }

                final AtomicInteger remaining = new AtomicInteger(users.size());
                final AtomicBoolean failed = new AtomicBoolean(false);
                // Добавим в список друзей в FireBase
                for (User newFriend : users) {
                    Map<String, Object> updateValues = new HashMap<>();
                    updateValues.put("name", newFriend.getName());
                    updateValues.put("photoUrl", newFriend.getPhotoUrl());
                    updateValues.put("userEmail", newFriend.getUserEmail());
                    friendsRef.child(newFriend.getUid()).updateChildren(updateValues,
                            new DatabaseReference.CompletionListener() {
                                @Override
                                public void onComplete(DatabaseError firebaseError, @NonNull DatabaseReference databaseReference) {
                                    if (firebaseError != null) {
                                        if (failed.compareAndSet(false, true)) {
                                            emitter.tryOnError(firebaseError.toException());
                                        }
                                        return;
                                    }
                                    if (remaining.decrementAndGet() == 0 && !failed.get() && !emitter.isDisposed()) {
                                        emitter.onNext(true);
                                        emitter.onComplete();
                                    }
                                }
                            });
                }
            }

            @Override
            public void onCancelled(@NonNull final DatabaseError databaseError) {
                emitter.tryOnError(databaseError.toException());
            }
        };
        emitter.setCancellable(() -> fbRef.removeEventListener(listener));
        fbRef.addListenerForSingleValueEvent(listener);
    }

    private static ArrayList<User> receiveUsersFromFirebase(DataSnapshot dataSnapshot) {
        ArrayList<User> users = new ArrayList<>();
        for (DataSnapshot childDataSnapshot : dataSnapshot.getChildren()) {
            User friend = childDataSnapshot.getValue(User.class);
            if (friend != null) {
                friend.setUid(childDataSnapshot.getKey());
                users.add(friend);
            }
        }
        return users;
    }

    public static Observable<Boolean> endLoadingToAdapterObservable(final DatabaseReference targetRef) {
        return Observable.create(new ObservableOnSubscribe<Boolean>() {
            @Override
            public void subscribe(final ObservableEmitter<Boolean> emitter) {
                if (targetRef == null) {
                    if (!emitter.isDisposed()) {
                        emitter.onNext(true);
                        emitter.onComplete();
                    }
                    return;
                }
                final ValueEventListener fbEventListener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                        if (!emitter.isDisposed()) {
                            emitter.onNext(true);
                            emitter.onComplete();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError databaseError) {
                        emitter.tryOnError(databaseError.toException());
                    }
                };
                emitter.setCancellable(() -> targetRef.removeEventListener(fbEventListener));
                targetRef.addListenerForSingleValueEvent(fbEventListener);
            }
        });
    }

    public static Observable<Boolean> sendShoppingListToFBObservable(final ShoppingList shoppingList,
                                                                      final Context context, final String userKey) {
        return Observable.create(new ObservableOnSubscribe<Boolean>() {
            @Override
            public void subscribe(final ObservableEmitter<Boolean> emitter) {
                FirebaseUser firebaseUser = FirebaseAuth.getInstance().getCurrentUser();
                if (firebaseUser == null) {
                    emitter.tryOnError(new IllegalStateException(context.getString(R.string.error_saving_user_data)));
                    return;
                }

                String userUid = firebaseUser.getUid();
                User prefUser = FirebaseUtil.readUserFromPref(context);
                String name = firebaseUser.getDisplayName() != null
                        ? firebaseUser.getDisplayName()
                        : (prefUser != null && prefUser.getName() != null ? prefUser.getName() : "Anonymous");
                String photoUrl = firebaseUser.getPhotoUrl() != null
                        ? firebaseUser.getPhotoUrl().toString()
                        : (prefUser != null ? prefUser.getPhotoUrl() : null);
                User currentUser = new User(userUid, name, photoUrl);

                // Отправим список покупок в FireBase
                Map<String, Object> updateValues = new HashMap<>();
                updateValues.put("content", shoppingList.convertShoppingListToString(context));
                updateValues.put("author", currentUser);
                updateValues.put("name", shoppingList.getName());
                // Сформируем идентификатор для списка - <id автора>_<название списка>
                String listId = userUid + "_" + shoppingList.getNameForFirebase();
                FirebaseUtil.getUsersRef().child(userKey).child(FirebaseUtil.SHOPPING_LISTS_PATH)
                        .child(listId).updateChildren(updateValues,
                                new DatabaseReference.CompletionListener() {
                                    @Override
                                    public void onComplete(DatabaseError firebaseError, @NonNull DatabaseReference databaseReference) {
                                        if (firebaseError != null) {
                                            emitter.tryOnError(new Throwable(context.getString(R.string.error_saving_user_data)));
                                        } else if (!emitter.isDisposed()) {
                                            emitter.onNext(true);
                                            emitter.onComplete();
                                        }
                                    }
                                });
            }
        });
    }

    public static Observable<Boolean> addFriendObservable(final User user) {
        return Observable.create(new ObservableOnSubscribe<Boolean>() {
            @Override
            public void subscribe(final ObservableEmitter<Boolean> emitter) {
                addUserToTable(FirebaseUtil.getFriendsRef(), user, emitter);
            }
        });
    }

    public static Observable<Boolean> addUserToBlackListObservable(final User user) {
        return Observable.create(new ObservableOnSubscribe<Boolean>() {
            @Override
            public void subscribe(final ObservableEmitter<Boolean> emitter) {
                addUserToTable(FirebaseUtil.getBlackListRef(), user, emitter);
            }
        });
    }

    private static void addUserToTable(DatabaseReference tableRef, final User user, final ObservableEmitter<Boolean> emitter) {
        if (user == null || tableRef == null) {
            emitter.tryOnError(new Throwable("User can not be added"));
            return;
        }

        Map<String, Object> updateValues = new HashMap<>();
        updateValues.put("name", user.getName());
        updateValues.put("photoUrl", user.getPhotoUrl());
        updateValues.put("userEmail", user.getUserEmail());
        tableRef.child(user.getUid()).updateChildren(updateValues,
                new DatabaseReference.CompletionListener() {
                    @Override
                    public void onComplete(DatabaseError firebaseError, @NonNull DatabaseReference databaseReference) {
                        if (firebaseError != null) {
                            emitter.tryOnError(firebaseError.toException());
                        } else if (!emitter.isDisposed()) {
                            emitter.onNext(true);
                            emitter.onComplete();
                        }
                    }
                });
    }

    public static Observable<AuthResult> signInObservable(final FirebaseAuth auth, final AuthCredential credential) {
        return Observable.create(new ObservableOnSubscribe<AuthResult>() {
            @Override
            public void subscribe(final ObservableEmitter<AuthResult> emitter) {
                auth.signInWithCredential(credential)
                        .addOnSuccessListener(result -> {
                            if (!emitter.isDisposed()) {
                                emitter.onNext(result);
                                emitter.onComplete();
                            }
                        })
                        .addOnFailureListener(emitter::tryOnError);
            }
        });
    }
}
