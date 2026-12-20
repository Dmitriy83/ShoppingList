package com.RightDirection.ShoppingList.activities;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.appcompat.app.AppCompatActivity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.fragments.InShopHelp1Fragment;
import com.RightDirection.ShoppingList.fragments.InShopHelp2Fragment;

public class HelpShoppingListInShopActivity extends AppCompatActivity {

    private Fragment fragment1;
    private Fragment fragment2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help_shopping_list_in_shop);

        Fragment existing1 = getSupportFragmentManager().findFragmentByTag("in_shop_help1");
        Fragment existing2 = getSupportFragmentManager().findFragmentByTag("in_shop_help2");
        fragment1 = existing1 != null ? existing1 : new InShopHelp1Fragment();
        fragment2 = existing2 != null ? existing2 : new InShopHelp2Fragment();

        FrameLayout fragmentContainer = findViewById(R.id.fragment_container);
        if (fragmentContainer != null) {
            if (savedInstanceState == null) {
                // Add the fragment to the 'fragment_container' FrameLayout
                getSupportFragmentManager()
                        .beginTransaction()
                        .add(R.id.fragment_container, fragment1, "in_shop_help1")
                        .addToBackStack(null)
                        .commit();
            }

            fragmentContainer.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) { onFragmentContainerClick(); }
            });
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

    private void onFragmentContainerClick() {
        // Заменим фрагмент
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        if (fragment1.isVisible()){
            ft.replace(R.id.fragment_container, fragment2, "in_shop_help2").addToBackStack(null);
        }else{
            ft.replace(R.id.fragment_container, fragment1, "in_shop_help1").addToBackStack(null);
        }
        ft.commit();
    }

    private void onBtnGotItClick() {
        setDoNotShowHelp();
        if (fragment2.isVisible()){ finish(); }

        // Заменим на следующий фрагмент
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment2, "in_shop_help2")
                .addToBackStack(null)
                .commit();
    }

    @Override
    protected void onPause() {
        setDoNotShowHelp();
        super.onPause();
    }

    private void setDoNotShowHelp() {
        if (fragment2.isVisible()){
            SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
            SharedPreferences.Editor editor = sharedPref.edit();
            editor.putBoolean(getApplicationContext().getString(R.string.pref_key_show_help_screens), false);
            editor.apply();
        }
    }
}