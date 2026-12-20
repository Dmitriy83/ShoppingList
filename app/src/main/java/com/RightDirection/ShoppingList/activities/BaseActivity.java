package com.RightDirection.ShoppingList.activities;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.enums.EXTRAS_KEYS;
import com.RightDirection.ShoppingList.fragments.AddNewUserDialogFragment;
import com.RightDirection.ShoppingList.fragments.ProgressDialogFragment;
import com.RightDirection.ShoppingList.models.User;
import com.RightDirection.ShoppingList.utils.Utils;
import com.google.android.material.navigation.NavigationView;

import java.util.ArrayList;

import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;

@SuppressLint("Registered")
public class BaseActivity extends AppCompatActivity {
    private static final String TAG_DIALOG_FRAGMENT = "tagDialogFragment";
    private static final int REQUEST_POST_NOTIFICATIONS = 1001;
    private BroadcastReceiver mServiceReceiver;
    private final CompositeDisposable mDisposables = new CompositeDisposable();

    protected void addDisposable(Disposable disposable) {
        if (disposable != null) {
            mDisposables.add(disposable);
        }
    }

    protected void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_POST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        applySystemBarInsets();
    }

    private void applySystemBarInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return;
        if (getWindow() == null || getWindow().isFloating()) return;

        final View content = findViewById(android.R.id.content);
        if (content == null) return;

        final View commonToolbar = findViewById(R.id.common_toolbar);
        final int toolbarInitTop = commonToolbar != null ? commonToolbar.getPaddingTop() : 0;
        final DrawerLayout drawerLayout = findViewById(R.id.drawer_layout);
        final View drawerMainContent = (drawerLayout != null && drawerLayout.getChildCount() > 0)
                ? drawerLayout.getChildAt(0) : null;
        final NavigationView navView = findViewById(R.id.nav_view);
        final View navHeader = (navView != null && navView.getHeaderCount() > 0)
                ? navView.getHeaderView(0) : null;
        final int navHeaderInitTop = navHeader != null ? navHeader.getPaddingTop() : 0;
        final View actionBarContainer = getWindow().getDecorView()
                .findViewById(androidx.appcompat.R.id.action_bar_container);

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(commonToolbar == null);
        }

        ViewCompat.setOnApplyWindowInsetsListener(content, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(bars.bottom, ime.bottom);

            if (commonToolbar != null && drawerMainContent != null) {
                commonToolbar.setPadding(
                        commonToolbar.getPaddingLeft(),
                        toolbarInitTop + bars.top,
                        commonToolbar.getPaddingRight(),
                        commonToolbar.getPaddingBottom());
                drawerMainContent.setPadding(bars.left, 0, bars.right, bottomInset);
                if (navHeader != null) {
                    navHeader.setPadding(
                            navHeader.getPaddingLeft(),
                            navHeaderInitTop + bars.top,
                            navHeader.getPaddingRight(),
                            navHeader.getPaddingBottom());
                }
                return windowInsets;
            } else if (commonToolbar != null) {
                commonToolbar.setPadding(
                        commonToolbar.getPaddingLeft(),
                        toolbarInitTop + bars.top,
                        commonToolbar.getPaddingRight(),
                        commonToolbar.getPaddingBottom());
                v.setPadding(bars.left, 0, bars.right, bottomInset);
                return WindowInsetsCompat.CONSUMED;
            } else if (actionBarContainer != null) {
                // ActionBarOverlayLayout уже задает topMargin для action_bar_container и передает
                // в content insets.top = statusBarTop + actionBarHeight. Не трогаем action_bar_container.
                v.setPadding(bars.left, bars.top, bars.right, bottomInset);
                return WindowInsetsCompat.CONSUMED;
            } else {
                v.setPadding(bars.left, bars.top, bars.right, bottomInset);
                return WindowInsetsCompat.CONSUMED;
            }
        });
        ViewCompat.requestApplyInsets(content);
    }

    @Override
    protected void onResume() {
        super.onResume();

        final IntentFilter serviceActiveFilter = new IntentFilter();
        serviceActiveFilter.addAction(Utils.ACTION_NOTIFICATION);
        serviceActiveFilter.addAction(Utils.ACTION_ADD_USER_TO_FRIENDS);
        mServiceReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) return;
                if (intent.getAction().equals(Utils.ACTION_NOTIFICATION)) {
                    String msg = intent.getStringExtra(EXTRAS_KEYS.NOTIFICATION.getValue());
                    Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                } else if (intent.getAction().equals(Utils.ACTION_ADD_USER_TO_FRIENDS)) {
                    ArrayList<User> unknownUsers = intent.getParcelableArrayListExtra(EXTRAS_KEYS.AUTHORS.getValue());
                    if (unknownUsers != null) {
                        for (int i = 0; unknownUsers.size() > i; i++) {
                            User user = unknownUsers.get(i);
                            boolean lastDialog = (i == 0); // Первый диалог будет закрыт последним
                            AddNewUserDialogFragment dialog = AddNewUserDialogFragment.newInstance(user, lastDialog);
                            dialog.show(getFragmentManager(), dialog.getTag());
                        }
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

    @Override
    protected void onStop() {
        super.onStop();
        mDisposables.clear();
    }

    void showProgressDialog(String message) {
        if (isFinishing() || isDestroyed()) return;
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        Fragment prev = getExistingDialogFragment();
        if (prev == null) {
            ProgressDialogFragment fragment = ProgressDialogFragment.newInstance(message);
            ft.add(fragment, TAG_DIALOG_FRAGMENT).commitAllowingStateLoss();
        }
    }

    void dismissProgressDialog() {
        if (isFinishing() || isDestroyed()) return;
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        Fragment prev = getExistingDialogFragment();
        if (prev != null) {
            ft.remove(prev).commitAllowingStateLoss();
        }
    }

    private Fragment getExistingDialogFragment() {
        return getSupportFragmentManager().findFragmentByTag(TAG_DIALOG_FRAGMENT);
    }
}
