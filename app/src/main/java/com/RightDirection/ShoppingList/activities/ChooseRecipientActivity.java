package com.RightDirection.ShoppingList.activities;

import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.NonNull;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.adapters.ListAdapterRecipients;
import com.RightDirection.ShoppingList.enums.EXTRAS_KEYS;
import com.RightDirection.ShoppingList.interfaces.IListItem;
import com.RightDirection.ShoppingList.models.ShoppingList;
import com.RightDirection.ShoppingList.utils.FirebaseObservables;
import com.RightDirection.ShoppingList.utils.FirebaseUtil;
import com.RightDirection.ShoppingList.utils.Utils;
import com.RightDirection.ShoppingList.views.CustomRecyclerView;
import com.RightDirection.ShoppingList.views.NpaLinearLayoutManager;
import com.google.firebase.database.DatabaseReference;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.functions.Consumer;

public class ChooseRecipientActivity extends BaseActivity implements
        ListAdapterRecipients.IOnRecipientChosenListener {

    private static final String TAG = "ChooseRecipientActivity";
    private ListAdapterRecipients mRecipientsAdapter;
    private ShoppingList mShoppingList;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_choose_recipient);

        mShoppingList = getIntent().getParcelableExtra(EXTRAS_KEYS.SHOPPING_LIST.getValue());
        if (mShoppingList != null){
            ArrayList<IListItem> products = getIntent().getParcelableArrayListExtra(EXTRAS_KEYS.PRODUCTS.getValue());
            if (products != null) mShoppingList.setProducts(products);
        }else {
            Log.e(TAG, getString(R.string.shopping_list_transfer_error));
            Toast.makeText(this, R.string.shopping_list_transfer_error, Toast.LENGTH_LONG).show();
            finish();
        }

        FloatingActionButton fabAddNewFriends = findViewById(R.id.fabAddNewFriends);
        assert fabAddNewFriends != null;
        fabAddNewFriends.setOnClickListener(fabAddNewFriendsOnClickListener);

        // Добавим текстовое поле для пустого списка
        TextView emptyView = findViewById(R.id.empty_view);
        CustomRecyclerView recyclerView = findViewById(R.id.rvRecipients);
        if (emptyView != null && recyclerView != null) recyclerView.setEmptyView(emptyView);
    }

    private final Button.OnClickListener fabAddNewFriendsOnClickListener = new Button.OnClickListener() {
        @Override
        public void onClick(View v) {
            Intent intent = new Intent(getApplicationContext(), FriendsActivity.class);
            startActivity(intent);
        }
    };

    @Override
    protected void onStart() {
        super.onStart();

        DatabaseReference friendsRef = FirebaseUtil.getFriendsRef();
        if (friendsRef == null) {
            finish();
            return;
        }

        // Обновление списка производим при каждом рестарте активности
        CustomRecyclerView recyclerView = findViewById(R.id.rvRecipients);
        assert recyclerView != null;
        showRecyclerViewProgressBar();
        // Используем этот метод для увеличения производительности,
        // т.к. содержимое не изменяет размер макета
        recyclerView.setHasFixedSize(true);
        recyclerView.setLayoutManager(new NpaLinearLayoutManager(this));
        mRecipientsAdapter = new ListAdapterRecipients(this, friendsRef);
        recyclerView.setAdapter(mRecipientsAdapter);
        mRecipientsAdapter.startListening();

        // Добавим слушателя на событие, которое будет вызываться один раз.
        // В данном случае, при окончании первоначальной загрузки данных в адаптер.
        addDisposable(FirebaseObservables.endLoadingToAdapterObservable(friendsRef)
                .timeout(Utils.TIMEOUT, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        new Consumer<Boolean>() {
                            @Override
                            public void accept(Boolean success) throws Exception {
                                hideRecyclerViewProgressBar();
                            }
                        },
                        new Consumer<Throwable>() {
                            @Override
                            public void accept(Throwable e) throws Exception {
                                hideRecyclerViewProgressBar();
                                if (e instanceof TimeoutException) {
                                    Toast.makeText(getApplicationContext(),
                                            R.string.connection_timeout_exceeded,
                                            Toast.LENGTH_LONG).show();
                                    TextView emptyView = findViewById(R.id.empty_view);
                                    assert emptyView != null;
                                    emptyView.setText(R.string.connection_timeout_exceeded);
                                } else{
                                    System.out.println(R.string.connection_failed + " " + e.getMessage());
                                }
                            }
                        }));
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Очистим адаптер, что прекратит чтение из Firebase
        if (mRecipientsAdapter != null) mRecipientsAdapter.stopListening();
    }

    private void showRecyclerViewProgressBar(){
        FrameLayout pb = findViewById(R.id.frameProgressBar);
        pb.setVisibility(View.VISIBLE);
    }

    private void hideRecyclerViewProgressBar(){
        FrameLayout pb = findViewById(R.id.frameProgressBar);
        pb.setVisibility(View.GONE);
    }

    @Override
    public void onRecipientChosen(String userKey) {
        showProgressDialog(getString(R.string.sending));

        addDisposable(FirebaseObservables.sendShoppingListToFBObservable(mShoppingList, this, userKey)
                .timeout(Utils.TIMEOUT, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        new Consumer<Boolean>() {
                            @Override
                            public void accept(Boolean success) throws Exception {
                                dismissProgressDialog();
                                Toast.makeText(getApplicationContext(), getString(R.string.sent_successfully),
                                        Toast.LENGTH_LONG).show();
                                finish();
                            }
                        },
                        new Consumer<Throwable>() {
                            @Override
                            public void accept(Throwable e) throws Exception {
                                dismissProgressDialog();
                                if (e instanceof TimeoutException) {
                                    Toast.makeText(getApplicationContext(), R.string.connection_timeout_exceeded,
                                            Toast.LENGTH_LONG).show();
                                } else{
                                    Toast.makeText(getApplicationContext(),
                                            getString(R.string.error_saving_user_data) + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                }
                                finish();
                            }
                        }));
    }
}
