package com.RightDirection.ShoppingList.activities;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.Fragment;
import androidx.appcompat.app.AppCompatActivity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.fragments.MainHelp1Fragment;

public class HelpMainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help_main);

        FrameLayout fragmentContainer = findViewById(R.id.fragment_container);
        if (fragmentContainer != null && savedInstanceState == null) {
            Fragment fragment1 = new MainHelp1Fragment();
            // Add the fragment to the 'fragment_container' FrameLayout
            getSupportFragmentManager()
                    .beginTransaction()
                    .add(R.id.fragment_container, fragment1, "help1")
                    .addToBackStack(null)
                    .commit();
        }

        Button btnGotIt = findViewById(R.id.btnGotIt);
        if (btnGotIt != null) btnGotIt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) { onBtnGotItClick(); }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Если в стеке всего один фрагмент, то не будем его убирать (иначе останется на форме одна кнопка), а закроем активность
                if (getSupportFragmentManager().getBackStackEntryCount() <= 1) {
                    finish();
                } else {
                    getSupportFragmentManager().popBackStack();
                }
            }
        });
    }

    private void onBtnGotItClick() {
        finish();
    }

    @Override
    protected void onPause() {
        SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        SharedPreferences.Editor editor = sharedPref.edit();
        editor.putBoolean(getApplicationContext().getString(R.string.pref_key_show_help_in_main_activity), false);
        editor.apply();
        super.onPause();
    }
}