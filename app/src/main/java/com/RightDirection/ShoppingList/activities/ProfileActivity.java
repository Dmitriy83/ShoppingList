package com.RightDirection.ShoppingList.activities;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.models.User;
import com.RightDirection.ShoppingList.services.ExchangeWorker;
import com.RightDirection.ShoppingList.utils.FirebaseObservables;
import com.RightDirection.ShoppingList.utils.FirebaseUtil;
import com.RightDirection.ShoppingList.utils.Utils;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import de.hdodenhof.circleimageview.CircleImageView;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.functions.Consumer;

public class ProfileActivity extends BaseActivity implements View.OnClickListener {

    private static final String TAG = "ProfileActivity";
    private ViewGroup mProfileUi;
    private ViewGroup mSignInUi;
    private FirebaseAuth mAuth;
    private CircleImageView mProfilePhoto;
    private TextView mProfileUsername;
    private GoogleSignInClient mGoogleSignInClient;

    private static final int RC_SIGN_IN = 103;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        // Подключим меню
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        // Добавим кнопку Up на toolbar
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) actionBar.setDisplayHomeAsUpEnabled(true);

        setTitle(R.string.authentication);

        // Initialize authentication and set up GoogleSignInClient
        mAuth = FirebaseAuth.getInstance();

        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestIdToken(getString(R.string.default_web_client_id))
                .build();
        mGoogleSignInClient = GoogleSignIn.getClient(this, gso);

        mSignInUi = findViewById(R.id.sign_in_ui);
        mProfileUi = findViewById(R.id.profile);

        mProfilePhoto = findViewById(R.id.profile_user_photo);
        mProfileUsername = findViewById(R.id.profile_user_name);

        findViewById(R.id.launch_sign_in).setOnClickListener(this);
        findViewById(R.id.sign_out_button).setOnClickListener(this);
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == R.id.launch_sign_in) {
            launchSignInIntent();
        } else if (id == R.id.sign_out_button) {
            mAuth.signOut();
            if (mGoogleSignInClient != null) {
                mGoogleSignInClient.signOut();
            }

            cancelReceiveShoppingListsAlarm();

            showSignedOutUI();
        }
    }

    private void launchSignInIntent() {
        Intent intent = mGoogleSignInClient.getSignInIntent();
        startActivityForResult(intent, RC_SIGN_IN);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == RC_SIGN_IN) {
            Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
            try {
                GoogleSignInAccount acct = task.getResult(ApiException.class);
                if (acct != null) {
                    firebaseAuthWithGoogle(acct);
                } else {
                    Log.d(TAG, "Google Sign-In returned null account.");
                }
            } catch (ApiException e) {
                Log.w(TAG, "Google Sign-In failed: code=" + e.getStatusCode(), e);
            }
        }
    }

    private void firebaseAuthWithGoogle(GoogleSignInAccount acct) {
        Log.d(TAG, "firebaseAuthWithGoogle:" + acct.getId());
        AuthCredential credential = GoogleAuthProvider.getCredential(acct.getIdToken(), null);
        showProgressDialog(getString(R.string.profile_progress_message));

        addDisposable(FirebaseObservables.signInObservable(mAuth, credential)
                .timeout(Utils.TIMEOUT, TimeUnit.MILLISECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        new Consumer<AuthResult>() {
                            @Override
                            public void accept(AuthResult result) {
                                handleFirebaseAuthResult(result);
                            }
                        },
                        new Consumer<Throwable>() {
                            @Override
                            public void accept(Throwable e) {
                                if (e instanceof TimeoutException) {
                                    Toast.makeText(getApplicationContext(), R.string.connection_timeout_exceeded,
                                            Toast.LENGTH_LONG).show();
                                } else {
                                    Toast.makeText(getApplicationContext(),
                                            getString(R.string.authentication_failed) + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                }
                                handleFirebaseAuthResult(null);
                            }
                        }));
    }

    private void handleFirebaseAuthResult(AuthResult result) {
        dismissProgressDialog();
        if (result != null && result.getUser() != null) {
            showSignedInUI(result.getUser());
            requestNotificationPermissionIfNeeded();
        } else {
            showSignedOutUI();
        }
    }

    private void showSignedInUI(FirebaseUser firebaseUser) {
        Log.d(TAG, "Showing signed in UI");
        mSignInUi.setVisibility(View.GONE);
        mProfileUi.setVisibility(View.VISIBLE);
        mProfileUsername.setVisibility(View.VISIBLE);
        mProfilePhoto.setVisibility(View.VISIBLE);
        if (firebaseUser.getDisplayName() != null) {
            mProfileUsername.setText(firebaseUser.getDisplayName());
        }

        if (firebaseUser.getPhotoUrl() != null) {
            loadProfileIcon(firebaseUser.getPhotoUrl().toString());
        }
        Map<String, Object> updateValues = new HashMap<>();
        String userName = firebaseUser.getDisplayName() != null ? firebaseUser.getDisplayName() : "Anonymous";
        updateValues.put("name", userName);
        String photoUrl = firebaseUser.getPhotoUrl() != null ? firebaseUser.getPhotoUrl().toString() : null;
        updateValues.put("photoUrl", photoUrl);
        // По адресу эл. почты будет осуществляться поиск друзей в базе
        String userEmail = firebaseUser.getEmail();
        updateValues.put(FirebaseUtil.EMAIL_KEY, userEmail);

        FirebaseUtil.getUsersRef().child(firebaseUser.getUid()).updateChildren(
                updateValues,
                new DatabaseReference.CompletionListener() {
                    @Override
                    public void onComplete(DatabaseError firebaseError, DatabaseReference databaseReference) {
                        if (firebaseError != null) {
                            Toast.makeText(getApplicationContext(),
                                    "Couldn't save user data: " + firebaseError.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });

        // Сохраним текущего пользователя в настройках, чтобы отображать информацию о нем,
        // даже если соединение с интернет отсутствует
        FirebaseUtil.writeUserToPref(this, new User(firebaseUser.getUid(), userName, photoUrl));
        ExchangeWorker.schedulePeriodicExchange(this);
    }

    private void loadProfileIcon(String url) {
        if (isFinishing() || isDestroyed()) return;
        Glide.with(this)
                .load(url)
                .apply(new RequestOptions()
                        .placeholder(R.drawable.ic_person_outline)
                        .fitCenter()
                        .dontAnimate()
                        .dontTransform())
                .into(mProfilePhoto);
    }

    private void showSignedOutUI() {
        Log.d(TAG, "Showing signed out UI");
        mProfileUsername.setText("");
        mSignInUi.setVisibility(View.VISIBLE);
        mProfileUi.setVisibility(View.GONE);

        // Очистим информацию о пользователе из настроек
        FirebaseUtil.removeUserFromPref(this);
    }

    private void cancelReceiveShoppingListsAlarm() {
        ExchangeWorker.cancelPeriodicExchange(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null && !currentUser.isAnonymous()) {
            dismissProgressDialog();
            showSignedInUI(currentUser);
        } else {
            showSignedOutUI();
        }
    }
}
