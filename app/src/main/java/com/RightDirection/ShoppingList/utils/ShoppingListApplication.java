package com.RightDirection.ShoppingList.utils;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.google.android.gms.ads.MobileAds;

import java.util.concurrent.atomic.AtomicBoolean;

import io.reactivex.plugins.RxJavaPlugins;

public class ShoppingListApplication extends Application {
    private static final String TAG = "ShoppingListApp";
    private static final AtomicBoolean sAdsInitialized = new AtomicBoolean(false);

    @Override
    public void onCreate() {
        super.onCreate();
        RxJavaPlugins.setErrorHandler(e -> Log.w(TAG, "Undeliverable RxJava error", e));
        // Добавим обработчик жизненного цикла приложения
        registerActivityLifecycleCallbacks(new AppLifecycleHandler());
    }

    public static void ensureMobileAdsInitialized(Context context) {
        if (context == null) return;
        if (sAdsInitialized.compareAndSet(false, true)) {
            final Context appContext = context.getApplicationContext();
            new Thread(() -> {
                try {
                    MobileAds.initialize(appContext);
                } catch (Throwable t) {
                    sAdsInitialized.set(false);
                    Log.w(TAG, "MobileAds initialization failed", t);
                }
            }, "MobileAdsInit").start();
        }
    }
}
