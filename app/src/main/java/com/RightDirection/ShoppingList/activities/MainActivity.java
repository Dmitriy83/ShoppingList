package com.RightDirection.ShoppingList.activities;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.CursorLoader;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.adapters.ListAdapterMainActivity;
import com.RightDirection.ShoppingList.enums.EXTRAS_KEYS;
import com.RightDirection.ShoppingList.fragments.InputNameDialogFragment;
import com.RightDirection.ShoppingList.interfaces.IListItem;
import com.RightDirection.ShoppingList.models.ShoppingList;
import com.RightDirection.ShoppingList.models.User;
import com.RightDirection.ShoppingList.services.ExchangeWorker;
import com.RightDirection.ShoppingList.utils.FirebaseUtil;
import com.RightDirection.ShoppingList.utils.SL_ContentProvider;
import com.RightDirection.ShoppingList.utils.Utils;
import com.RightDirection.ShoppingList.views.CustomRecyclerView;
import com.RightDirection.ShoppingList.views.NpaLinearLayoutManager;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigation.NavigationView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

public class MainActivity extends BaseActivity implements android.app.LoaderManager.LoaderCallbacks<Cursor>,
        InputNameDialogFragment.IInputListNameDialogListener, NavigationView.OnNavigationItemSelectedListener {

    private ArrayList<IListItem> mShoppingLists;
    private ListAdapterMainActivity mShoppingListsAdapter;
    private DrawerLayout mDrawerLayout;
    private OnBackPressedCallback mDrawerBackCallback;
    private BroadcastReceiver mServiceReceiver;
    private boolean mUserSignInInfoExpanded = false;
    private static final String TAG = MainActivity.class.getSimpleName();
    private static final int REQUEST_INVITE = 5;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Запустим главную активность
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);

        // Установим заголовок активности
        setTitle(getString(R.string.main_activity_title));

        // Подключим панель навигации
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        mDrawerLayout = findViewById(R.id.drawer_layout);
        mDrawerBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                mDrawerLayout.closeDrawer(GravityCompat.START);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, mDrawerBackCallback);

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, mDrawerLayout, toolbar, R.string.navigation_drawer_open,
                R.string.navigation_drawer_close) {
            @Override
            public void onDrawerOpened(View drawerView) {
                super.onDrawerOpened(drawerView);
                mDrawerBackCallback.setEnabled(true);
            }

            @Override
            public void onDrawerClosed(View drawerView) {
                super.onDrawerClosed(drawerView);
                mDrawerBackCallback.setEnabled(false);
                // При след. открытии инфо пользователя должно быть свернуто
                mUserSignInInfoExpanded = false;
                configNavView();
            }
        };
        mDrawerLayout.addDrawerListener(toggle);
        toggle.syncState();
        NavigationView navigationView = findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);

        // Подключим обработчики
        FloatingActionButton fabAddNewShoppingList = findViewById(R.id.fabAddNewShoppingList);
        if (fabAddNewShoppingList != null) {
            fabAddNewShoppingList.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) { onFabAddNewShoppingListClick(view); }
            });
        }

        CustomRecyclerView recyclerView = findViewById(R.id.rvShoppingLists);
        // Используем этот метод для увеличения производительности,
        // т.к. содержимое не изменяет размер макета
        recyclerView.setHasFixedSize(true);
        recyclerView.setLayoutManager(new NpaLinearLayoutManager(this));

        // Создаем массив для хранения списков покупок
        mShoppingLists = new ArrayList<>();
        // Создадим новый адаптер для работы со списками покупок
        mShoppingListsAdapter = new ListAdapterMainActivity(this,
                mShoppingLists);

        // Привяжем адаптер к элементу управления
        recyclerView.setAdapter(mShoppingListsAdapter);

        // Заполним списки покупок из базы данных
        getLoaderManager().initLoader(0, null, this);

        // Добавим текстовое поле для пустого списка
        TextView emptyView = findViewById(R.id.empty_view);
        if (emptyView != null) recyclerView.setEmptyView(emptyView);

        if (FirebaseUtil.userSignedIn(this)) {
            ExchangeWorker.schedulePeriodicExchange(this);
            requestNotificationPermissionIfNeeded();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        configNavView();
    }

    private void configNavView() {
        // Скроем/отобразим кнопки "Sign in"/"Profile"
        NavigationView navView = findViewById(R.id.nav_view);
        assert navView != null;
        View headerLayout = navView.getHeaderView(0);
        View appTitle = headerLayout.findViewById(R.id.appTitle);
        View userSignInInfo = headerLayout.findViewById(R.id.userSignInInfo);
        navView.getMenu().clear();
        if (FirebaseUtil.userSignedIn(this)) {
            navView.inflateMenu(R.menu.activity_main_menu_authorized);

            appTitle.setVisibility(View.GONE);
            userSignInInfo.setVisibility(View.VISIBLE);

            MenuItem actionSignIn = navView.getMenu().findItem(R.id.action_sign_in);
            if (actionSignIn != null) actionSignIn.setVisible(false);

            User user = FirebaseUtil.readUserFromPref(this);
            if (user != null) {
                TextView txtUserName = userSignInInfo.findViewById(R.id.txtUserName);
                txtUserName.setText(user.getName());
                ImageView userPhoto = userSignInInfo.findViewById(R.id.imgUserPhoto);
                Glide.with(this)
                        .load(user.getPhotoUrl())
                        .apply(new RequestOptions()
                                .placeholder(android.R.drawable.sym_def_app_icon)
                                .fitCenter()
                                .dontAnimate()
                                .dontTransform())
                        .into(userPhoto);
            }

        } else {
            navView.inflateMenu(R.menu.activity_main_menu);

            appTitle.setVisibility(View.VISIBLE);
            userSignInInfo.setVisibility(View.GONE);
        }

        MenuItem actionEditUnits = navView.getMenu().findItem(R.id.action_edit_units_list);
        if (actionEditUnits != null) {
            actionEditUnits.setVisible(Utils.showUnits(this));
        }

        final View arrowDropDown = userSignInInfo.findViewById(R.id.imgArrowDropDown);
        arrowDropDown.setVisibility(View.VISIBLE); // по умолчанию
        final View arrowDropUp = userSignInInfo.findViewById(R.id.imgArrowDropUp);
        arrowDropUp.setVisibility(View.GONE);
        userSignInInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { onUserSignInInfoClick(v); }
        });
    }

    private void onUserSignInInfoClick(View userSignInInfo) {
        // Изменяем стрелку и подменяем меню
        NavigationView navView = findViewById(R.id.nav_view);
        final View arrowDropDown = userSignInInfo.findViewById(R.id.imgArrowDropDown);
        final View arrowDropUp = userSignInInfo.findViewById(R.id.imgArrowDropUp);
        if (mUserSignInInfoExpanded) {
            navView.getMenu().clear();
            navView.inflateMenu(R.menu.activity_main_menu_authorized);
            arrowDropDown.setVisibility(View.VISIBLE);
            arrowDropUp.setVisibility(View.GONE);
        } else {
            navView.getMenu().clear();
            navView.inflateMenu(R.menu.activity_main_user_authorized_actions);
            arrowDropDown.setVisibility(View.GONE);
            arrowDropUp.setVisibility(View.VISIBLE);
        }
        mUserSignInInfoExpanded = !mUserSignInInfoExpanded;
    }

    @Override
    protected void onStop() {
        super.onStop();

        if (mDrawerLayout.isDrawerOpen(GravityCompat.START)) {
            mDrawerLayout.closeDrawer(GravityCompat.START);
        }
        if (mDrawerBackCallback != null) {
            mDrawerBackCallback.setEnabled(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mDrawerBackCallback != null && mDrawerLayout != null) {
            mDrawerBackCallback.setEnabled(mDrawerLayout.isDrawerOpen(GravityCompat.START));
        }

        // Необходимо перезапустить загрузчик, например, при смене ориентации экрана
        getLoaderManager().restartLoader(0, null, this);

        // Откроем подсказку, если необходимо
        if (Utils.showHelpMainActivity(getApplicationContext()))
            startActivity(new Intent(this, HelpMainActivity.class));

        final IntentFilter serviceActiveFilter = new IntentFilter();
        serviceActiveFilter.addAction(Utils.ACTION_UPDATE_MAIN_ACTIVITY);
        mServiceReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) return;

                if (intent.getAction().equals(Utils.ACTION_UPDATE_MAIN_ACTIVITY)) {
                    ArrayList<ShoppingList> loadedShoppingLists = intent.getParcelableArrayListExtra(EXTRAS_KEYS.SHOPPING_LISTS.getValue());
                    if (loadedShoppingLists != null) {
                        updateWithLoadedShoppingLists(loadedShoppingLists);
                    }
                }
            }
        };
        ContextCompat.registerReceiver(this, mServiceReceiver, serviceActiveFilter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onPause() {
        super.onPause();
        this.unregisterReceiver(mServiceReceiver);
    }

    private void updateWithLoadedShoppingLists(ArrayList<ShoppingList> loadedShoppingLists) {
        for (ShoppingList newShoppingList : loadedShoppingLists) {
            mShoppingListsAdapter.add(newShoppingList);
        }
        mShoppingListsAdapter.notifyDataSetChanged();
    }

    private void onFabAddNewShoppingListClick(View view) {
        Intent intent = new Intent(view.getContext(), ShoppingListEditingActivity.class);
        startActivity(intent);
    }

    @Override
    public android.content.Loader<Cursor> onCreateLoader(int id, Bundle args) {
        return new CursorLoader(this, SL_ContentProvider.SHOPPING_LISTS_CONTENT_URI,
                null, null, null, null);
    }

    @Override
    public void onLoadFinished(android.content.Loader<Cursor> loader, Cursor data) {
        // Получаем только имена и идентификаторы списков
        mShoppingLists.clear();
        while (data.moveToNext()) {
            ShoppingList newShoppingList = new ShoppingList(data);
            mShoppingLists.add(newShoppingList);
        }

        if (Utils.sortShoppingListsInReverseOrder(this)) {
            // Отсортируем список, чтобы вверху был последним добавленный список
            Collections.sort(mShoppingLists, new Comparator<IListItem>() {
                @Override
                public int compare(IListItem lhs, IListItem rhs) {
                    return Long.compare(rhs.getId(), lhs.getId());
                }
            });
        }
        mShoppingListsAdapter.notifyDataSetChanged();
    }

    @Override
    public void onLoaderReset(android.content.Loader<Cursor> loader) {
    }

    @Override
    public void onDialogPositiveClick(String listName, long listID, boolean isProduct) {
        // Создадим вспомогательный объект ShoppingList и вызовем команду переименования
        ShoppingList renamedSL = new ShoppingList(listID, listName);
        renamedSL.renameInDB(getApplicationContext());
        mShoppingListsAdapter.updateItem(renamedSL);
    }

    @Override
    public void onDialogNegativeClick() {
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        handleItemClick(item.getItemId());
        return true;
    }

    private void handleItemClick(int id) {
        if (id == R.id.action_settings) {
            Intent intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_edit_products_list) {
            Intent intent = new Intent(this, ProductsListActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_edit_units_list) {
            Intent intent = new Intent(this, UnitsListActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_edit_categories_list) {
            Intent intent = new Intent(this, CategoriesListActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_feedback) {
            try {
                startActivity(Utils.getSendEmailIntent(getString(R.string.feedback_email),
                        getString(R.string.feedback),
                        "\n\n\n\n" + getString(R.string.email_body_divider)
                                + "\n" + Utils.getDeviceName() + "\nAndroid " + Build.VERSION.RELEASE,
                        null));
            } catch (ActivityNotFoundException e) {
                Log.w(TAG, "Email activity not found", e);
                Toast.makeText(this, R.string.email_activity_not_found_exception_text,
                        Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Log.w(TAG, "Exception raises during sending mail", e);
            }
        } else if (id == R.id.action_estimate) {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(Uri.parse(getString(R.string.market_app_link)));
            startActivity(intent);
        } else if (id == R.id.action_sign_in || id == R.id.action_profile) {
            Intent intent = new Intent(this, ProfileActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_friends) {
            if (FirebaseUtil.userSignedIn(this)) {
                Intent intent = new Intent(this, FriendsActivity.class);
                startActivity(intent);
            }
        } else if (id == R.id.action_black_list) {
            if (FirebaseUtil.userSignedIn(this)) {
                Intent intent = new Intent(this, BlackListActivity.class);
                startActivity(intent);
            }
        } else if (id == R.id.action_receive_shopping_lists) {
            if (FirebaseUtil.userSignedIn(this)) {
                receiveShoppingListsFromFirebase();
            }
        } else if (id == R.id.action_invite_friends) {
            Utils.sendInvitation(this, getString(R.string.invitation_message), REQUEST_INVITE);
        }
    }

    private void receiveShoppingListsFromFirebase() {
        FirebaseUtil.restartServiceToReceiveShoppingListsFromFirebase(this);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        Log.d(TAG, "onActivityResult: requestCode=" + requestCode + ", resultCode=" + resultCode);

        if (requestCode == REQUEST_INVITE) {
            Log.d(TAG, "Invite chooser finished with resultCode=" + resultCode);
        }
    }
}
