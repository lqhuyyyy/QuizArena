package com.nt118.quizarena.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;

import com.facebook.CallbackManager;
import com.facebook.FacebookCallback;
import com.facebook.FacebookException;
import com.facebook.FacebookSdk;
import com.facebook.login.LoginManager;
import com.facebook.login.LoginResult;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.util.Arrays;

/** Login with email/password, Google Credential Manager, or Facebook Login. */
public class LoginActivity extends AppCompatActivity {

    private EditText edtEmail;
    private EditText edtPassword;
    private CheckBox cbRememberLogin;
    private ProgressBar progressBar;
    private View[] authControls;
    private SessionManager sessionManager;
    private CredentialManager credentialManager;
    private CallbackManager facebookCallbackManager;
    private CancellationSignal googleSignInCancellationSignal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        sessionManager = new SessionManager(this);
        credentialManager = CredentialManager.create(getApplicationContext());
        facebookCallbackManager = CallbackManager.Factory.create();

        edtEmail = findViewById(R.id.edtLoginEmail);
        edtPassword = findViewById(R.id.edtLoginPassword);
        cbRememberLogin = findViewById(R.id.cbRememberLogin);
        progressBar = findViewById(R.id.loginProgressBar);
        authControls = new View[]{
                findViewById(R.id.btnLoginSubmit),
                findViewById(R.id.btnGoogleSignIn),
                findViewById(R.id.btnFacebookSignIn),
                findViewById(R.id.btnGoRegister),
                findViewById(R.id.tvForgotPassword)
        };

        findViewById(R.id.btnLoginSubmit).setOnClickListener(v -> attemptEmailLogin());
        findViewById(R.id.btnGoogleSignIn).setOnClickListener(v -> beginGoogleSignIn());
        findViewById(R.id.btnFacebookSignIn).setOnClickListener(v -> beginFacebookSignIn());
        findViewById(R.id.tvForgotPassword).setOnClickListener(v -> showForgotPasswordDialog());
        findViewById(R.id.btnGoRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));

        registerFacebookCallback();

        UserProfile existingUser = sessionManager.getCurrentUser();
        boolean remember = getSharedPreferences("quizarena_login_prefs", MODE_PRIVATE)
                .getBoolean("remember_login", true);
        if (cbRememberLogin != null) {
            cbRememberLogin.setChecked(remember);
        }
        if (remember
                && existingUser != null
                && existingUser.getEmail() != null
                && !existingUser.getEmail().trim().isEmpty()
                && !"dev_mock".equals(existingUser.getAuthProvider())) {
            edtEmail.setText(existingUser.getEmail());
        }
    }

    private void attemptEmailLogin() {
        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (!QuizValidator.isValidEmail(email)) {
            edtEmail.setError("Vui lòng nhập email hợp lệ");
            return;
        }
        if (password.length() < 6) {
            edtPassword.setError("Mật khẩu phải từ 6 ký tự trở lên");
            return;
        }

        setLoading(true);
        SocialAuthHelper.signInWithEmail(this, email, password, createAuthCallback("Email"));
    }

    private void beginGoogleSignIn() {
        if (!ensureFirebaseConfigured()) return;

        String webClientId = getString(R.string.google_web_client_id).trim();
        if (webClientId.isEmpty() || webClientId.startsWith("YOUR_")) {
            Toast.makeText(this,
                    "Chưa cấu hình Google Web Client ID trong strings.xml.", Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true);
        try {
            GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .build();
            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build();

            googleSignInCancellationSignal = new CancellationSignal();
            credentialManager.getCredentialAsync(
                    this,
                    request,
                    googleSignInCancellationSignal,
                    command -> runOnUiThread(command),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(GetCredentialResponse result) {
                            handleGoogleCredential(result.getCredential());
                        }

                        @Override
                        public void onError(GetCredentialException error) {
                            showAuthError("Google", error.getLocalizedMessage());
                        }
                    }
            );
        } catch (Exception error) {
            showAuthError("Google", error.getLocalizedMessage());
        }
    }

    private void handleGoogleCredential(Credential credential) {
        if (!(credential instanceof CustomCredential)
                || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            showAuthError("Google", "Google không trả về thông tin đăng nhập hợp lệ.");
            return;
        }

        try {
            GoogleIdTokenCredential googleCredential =
                    GoogleIdTokenCredential.createFrom(((CustomCredential) credential).getData());
            SocialAuthHelper.signInWithGoogleIdToken(
                    this, googleCredential.getIdToken(), createAuthCallback("Google"));
        } catch (Exception error) {
            showAuthError("Google", error.getLocalizedMessage());
        }
    }

    private void beginFacebookSignIn() {
        if (!ensureFirebaseConfigured()) return;

        String appId = getString(R.string.facebook_app_id).trim();
        String clientToken = getString(R.string.facebook_client_token).trim();
        if ("000000000000000".equals(appId) || !appId.matches("\\d+")) {
            Toast.makeText(this, "Chưa cấu hình Facebook App ID trong strings.xml.", Toast.LENGTH_LONG).show();
            return;
        }
        if (clientToken.isEmpty() || clientToken.startsWith("placeholder")) {
            Toast.makeText(this, "Chưa cấu hình Facebook Client Token trong strings.xml.", Toast.LENGTH_LONG).show();
            return;
        }

        try {
            // Facebook SDK auto-init is disabled in the manifest until real credentials are available.
            FacebookSdk.setAutoInitEnabled(true);
            FacebookSdk.fullyInitialize();
            setLoading(true);
            LoginManager.getInstance().logInWithReadPermissions(
                    this, Arrays.asList("email", "public_profile"));
        } catch (Exception error) {
            showAuthError("Facebook", error.getLocalizedMessage());
        }
    }

    private void registerFacebookCallback() {
        LoginManager.getInstance().registerCallback(facebookCallbackManager, new FacebookCallback<LoginResult>() {
            @Override
            public void onSuccess(LoginResult result) {
                if (result == null || result.getAccessToken() == null) {
                    showAuthError("Facebook", "Facebook không trả về access token hợp lệ.");
                    return;
                }
                SocialAuthHelper.signInWithFacebookToken(
                        LoginActivity.this,
                        result.getAccessToken().getToken(),
                        createAuthCallback("Facebook"));
            }

            @Override
            public void onCancel() {
                setLoading(false);
            }

            @Override
            public void onError(FacebookException error) {
                showAuthError("Facebook", error.getLocalizedMessage());
            }
        });
    }

    private SocialAuthHelper.AuthResultCallback createAuthCallback(String provider) {
        return new SocialAuthHelper.AuthResultCallback() {
            @Override
            public void onSuccess(UserProfile profile) {
                if (isFinishing() || isDestroyed()) return;
                boolean remember = cbRememberLogin == null || cbRememberLogin.isChecked();
                getSharedPreferences("quizarena_login_prefs", MODE_PRIVATE)
                        .edit()
                        .putBoolean("remember_login", remember)
                        .apply();
                sessionManager.saveUser(profile);
                startActivity(new Intent(LoginActivity.this, MainActivity.class));
                finish();
            }

            @Override
            public void onError(String message) {
                showAuthError(provider, message);
            }
        };
    }

    private void showForgotPasswordDialog() {
        EditText input = new EditText(this);
        input.setHint("Nhập email cần khôi phục mật khẩu");
        input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (edtEmail.getText() != null) {
            input.setText(edtEmail.getText().toString().trim());
        }

        new AlertDialog.Builder(this)
                .setTitle("Khôi phục mật khẩu")
                .setMessage("Hệ thống sẽ gửi liên kết đặt lại mật khẩu về email của bạn.")
                .setView(input)
                .setPositiveButton("Gửi email", (dialog, which) -> {
                    String resetEmail = input.getText().toString().trim();
                    if (!QuizValidator.isValidEmail(resetEmail)) {
                        Toast.makeText(this, "Vui lòng nhập email hợp lệ.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!FirebaseRepository.getInstance().isFirebaseConfigured(this)) {
                        Toast.makeText(this,
                                "Khôi phục mật khẩu cần cấu hình Firebase (google-services.json).",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    FirebaseAuth.getInstance().sendPasswordResetEmail(resetEmail)
                            .addOnSuccessListener(unused -> Toast.makeText(
                                    this,
                                    "Đã gửi email đặt lại mật khẩu tới " + resetEmail,
                                    Toast.LENGTH_LONG
                            ).show())
                            .addOnFailureListener(e -> showAuthError("Khôi phục", e.getLocalizedMessage()));
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private boolean ensureFirebaseConfigured() {
        if (FirebaseRepository.getInstance().isFirebaseConfigured(this)) return true;
        Toast.makeText(this,
                "Đăng nhập mạng xã hội cần Firebase. Hãy thêm google-services.json và bật provider trong Firebase Console.",
                Toast.LENGTH_LONG).show();
        return false;
    }

    private void showAuthError(String provider, String message) {
        if (isFinishing() || isDestroyed()) return;
        setLoading(false);
        String detail = message == null || message.trim().isEmpty()
                ? "Không thể hoàn tất đăng nhập."
                : message;
        Toast.makeText(this, "Đăng nhập " + provider + " thất bại: " + detail, Toast.LENGTH_LONG).show();
    }

    private void setLoading(boolean loading) {
        if (progressBar != null) {
            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (authControls != null) {
            for (View control : authControls) {
                control.setEnabled(!loading);
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        facebookCallbackManager.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onDestroy() {
        if (googleSignInCancellationSignal != null) {
            googleSignInCancellationSignal.cancel();
        }
        super.onDestroy();
    }
}
