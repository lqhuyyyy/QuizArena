package com.nt118.quizarena.ui.auth;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.util.Arrays;

/**
 * Splash-to-Auth entrance (Qiaomu UI Learn motion & Minimalism) + Login/Register
 * with Email/Password, Google Credential Manager, and Facebook Login.
 */
public class LoginActivity extends AppCompatActivity {

    private static final float HERO_LOGO_SCALE = 2.3f;
    private static final long INTRO_POP_DURATION_MS = 450L;
    private static final long INTRO_HOLD_DELAY_MS = 620L;
    private static final long INTRO_SHRINK_DURATION_MS = 680L;
    private static final long INTRO_REVEAL_DELAY_MS = 160L;
    private static final long INTRO_REVEAL_DURATION_MS = 520L;

    private View rootLoginFrame;
    private View viewSplashGlow;
    private View layoutLoginContainer;
    private View cardLoginHeroLogo;
    private View layoutAuthRevealGroup;
    private ViewGroup cardAuthForm;

    private TextView btnTabLogin;
    private TextView btnTabRegister;
    private TextView tvAuthCardHeading;
    private TextInputLayout tilDisplayName;
    private EditText edtDisplayName;
    private EditText edtEmail;
    private EditText edtPassword;
    private View layoutLoginOptionsRow;
    private CheckBox cbRememberLogin;
    private MaterialButton btnLoginSubmit;
    private MaterialButton btnGoRegister;
    private ProgressBar progressBar;
    private View[] authControls;

    private boolean isRegisterMode = false;
    private boolean introTransitionStarted = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingShrinkRunnable;
    private AnimatorSet activeIntroAnimator;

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

        bindViews();
        setupListeners();
        registerFacebookCallback();
        restoreRememberedEmail();

        if (savedInstanceState == null && areAnimationsEnabled()) {
            scheduleHeroIntroAnimation();
        } else {
            showSettledAuthState();
        }
    }

    private void bindViews() {
        rootLoginFrame = findViewById(R.id.rootLoginFrame);
        viewSplashGlow = findViewById(R.id.viewSplashGlow);
        layoutLoginContainer = findViewById(R.id.layoutLoginContainer);
        cardLoginHeroLogo = findViewById(R.id.cardLoginHeroLogo);
        layoutAuthRevealGroup = findViewById(R.id.layoutAuthRevealGroup);
        cardAuthForm = findViewById(R.id.cardAuthForm);

        btnTabLogin = findViewById(R.id.btnTabLogin);
        btnTabRegister = findViewById(R.id.btnTabRegister);
        tvAuthCardHeading = findViewById(R.id.tvAuthCardHeading);
        tilDisplayName = findViewById(R.id.tilLoginDisplayName);
        edtDisplayName = findViewById(R.id.edtLoginDisplayName);
        edtEmail = findViewById(R.id.edtLoginEmail);
        edtPassword = findViewById(R.id.edtLoginPassword);
        layoutLoginOptionsRow = findViewById(R.id.layoutLoginOptionsRow);
        cbRememberLogin = findViewById(R.id.cbRememberLogin);
        btnLoginSubmit = findViewById(R.id.btnLoginSubmit);
        btnGoRegister = findViewById(R.id.btnGoRegister);
        progressBar = findViewById(R.id.loginProgressBar);

        authControls = new View[]{
                btnTabLogin,
                btnTabRegister,
                btnLoginSubmit,
                findViewById(R.id.btnGoogleSignIn),
                findViewById(R.id.btnFacebookSignIn),
                btnGoRegister,
                findViewById(R.id.tvForgotPassword)
        };
    }

    private void setupListeners() {
        btnTabLogin.setOnClickListener(v -> switchAuthMode(false, true));
        btnTabRegister.setOnClickListener(v -> switchAuthMode(true, true));
        btnGoRegister.setOnClickListener(v -> switchAuthMode(!isRegisterMode, true));

        btnLoginSubmit.setOnClickListener(v -> {
            if (isRegisterMode) {
                attemptEmailRegister();
            } else {
                attemptEmailLogin();
            }
        });
        findViewById(R.id.btnGoogleSignIn).setOnClickListener(v -> beginGoogleSignIn());
        findViewById(R.id.btnFacebookSignIn).setOnClickListener(v -> beginFacebookSignIn());
        findViewById(R.id.tvForgotPassword).setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void restoreRememberedEmail() {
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

    /**
     * Hiệu ứng mở màn tối giản theo Qiaomu UI Learn:
     * Màn hình trống chỉ có logo Quiz Arena phóng lớn ở chính giữa -> thu nhỏ & trượt mượt lên đầu trang
     * theo đường cong cubic-bezier(0.4, 0, 0.2, 1) -> mở khối Đăng nhập / Đăng ký.
     */
    private void scheduleHeroIntroAnimation() {
        rootLoginFrame.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                rootLoginFrame.getViewTreeObserver().removeOnPreDrawListener(this);
                int rootHeight = rootLoginFrame.getHeight();
                if (rootHeight <= 0) {
                    showSettledAuthState();
                    return true;
                }

                float logoFinalCenterY = layoutLoginContainer.getTop()
                        + cardLoginHeroLogo.getTop()
                        + (cardLoginHeroLogo.getHeight() / 2f);
                float startTranslationY = Math.max(0f, (rootHeight / 2f) - logoFinalCenterY);
                float revealOffsetPx = 36f * getResources().getDisplayMetrics().density;

                // Khung hình 0: Màn hình trống chỉ hiện logo phóng lớn ở tâm
                cardLoginHeroLogo.setTranslationY(startTranslationY);
                cardLoginHeroLogo.setScaleX(1.85f);
                cardLoginHeroLogo.setScaleY(1.85f);
                cardLoginHeroLogo.setAlpha(0f);

                viewSplashGlow.setVisibility(View.VISIBLE);
                viewSplashGlow.setAlpha(0f);
                viewSplashGlow.setScaleX(0.75f);
                viewSplashGlow.setScaleY(0.75f);

                layoutAuthRevealGroup.setAlpha(0f);
                layoutAuthRevealGroup.setTranslationY(revealOffsetPx);
                setControlsEnabled(false);

                // Cho phép người dùng chạm bất kỳ đâu để bỏ qua thời gian giữ logo
                rootLoginFrame.setOnClickListener(v -> triggerShrinkToAuth());

                // Pha 1: Pop đàn hồi nhẹ cho logo ở chính giữa màn hình trống
                AnimatorSet popIn = new AnimatorSet();
                ObjectAnimator logoAlpha = ObjectAnimator.ofFloat(cardLoginHeroLogo, View.ALPHA, 0f, 1f);
                ObjectAnimator logoScaleX = ObjectAnimator.ofFloat(cardLoginHeroLogo, View.SCALE_X, 1.85f, HERO_LOGO_SCALE);
                ObjectAnimator logoScaleY = ObjectAnimator.ofFloat(cardLoginHeroLogo, View.SCALE_Y, 1.85f, HERO_LOGO_SCALE);
                ObjectAnimator glowAlpha = ObjectAnimator.ofFloat(viewSplashGlow, View.ALPHA, 0f, 0.85f);
                ObjectAnimator glowScaleX = ObjectAnimator.ofFloat(viewSplashGlow, View.SCALE_X, 0.75f, 1.08f);
                ObjectAnimator glowScaleY = ObjectAnimator.ofFloat(viewSplashGlow, View.SCALE_Y, 0.75f, 1.08f);

                popIn.playTogether(logoAlpha, logoScaleX, logoScaleY, glowAlpha, glowScaleX, glowScaleY);
                popIn.setDuration(INTRO_POP_DURATION_MS);
                popIn.setInterpolator(new OvershootInterpolator(1.1f));
                popIn.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (isFinishing() || isDestroyed() || introTransitionStarted) return;
                        pendingShrinkRunnable = LoginActivity.this::triggerShrinkToAuth;
                        mainHandler.postDelayed(pendingShrinkRunnable, INTRO_HOLD_DELAY_MS);
                    }
                });

                activeIntroAnimator = popIn;
                popIn.start();
                return true;
            }
        });
    }

    private void triggerShrinkToAuth() {
        if (introTransitionStarted || isFinishing() || isDestroyed()) return;
        introTransitionStarted = true;
        rootLoginFrame.setOnClickListener(null);
        rootLoginFrame.setClickable(false);

        if (pendingShrinkRunnable != null) {
            mainHandler.removeCallbacks(pendingShrinkRunnable);
            pendingShrinkRunnable = null;
        }
        if (activeIntroAnimator != null && activeIntroAnimator.isRunning()) {
            activeIntroAnimator.cancel();
        }

        // Đường cong chuẩn Qiaomu Easing: cubic-bezier(0.4, 0, 0.2, 1) (khởi tốc nhanh, đáp êm)
        PathInterpolator standardCurve = new PathInterpolator(0.4f, 0f, 0.2f, 1f);
        PathInterpolator easeOutCurve = new PathInterpolator(0f, 0f, 0.2f, 1f);

        AnimatorSet shrinkSet = new AnimatorSet();
        ObjectAnimator moveY = ObjectAnimator.ofFloat(
                cardLoginHeroLogo, View.TRANSLATION_Y, cardLoginHeroLogo.getTranslationY(), 0f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                cardLoginHeroLogo, View.SCALE_X, cardLoginHeroLogo.getScaleX(), 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                cardLoginHeroLogo, View.SCALE_Y, cardLoginHeroLogo.getScaleY(), 1f);
        ObjectAnimator ensureLogoVisible = ObjectAnimator.ofFloat(
                cardLoginHeroLogo, View.ALPHA, cardLoginHeroLogo.getAlpha(), 1f);
        shrinkSet.playTogether(moveY, scaleX, scaleY, ensureLogoVisible);
        shrinkSet.setDuration(INTRO_SHRINK_DURATION_MS);
        shrinkSet.setInterpolator(standardCurve);

        AnimatorSet glowFade = new AnimatorSet();
        glowFade.playTogether(
                ObjectAnimator.ofFloat(viewSplashGlow, View.ALPHA, viewSplashGlow.getAlpha(), 0f),
                ObjectAnimator.ofFloat(viewSplashGlow, View.SCALE_X, viewSplashGlow.getScaleX(), 0.55f),
                ObjectAnimator.ofFloat(viewSplashGlow, View.SCALE_Y, viewSplashGlow.getScaleY(), 0.55f)
        );
        glowFade.setDuration(420L);
        glowFade.setInterpolator(standardCurve);

        AnimatorSet revealSet = new AnimatorSet();
        revealSet.playTogether(
                ObjectAnimator.ofFloat(layoutAuthRevealGroup, View.ALPHA, layoutAuthRevealGroup.getAlpha(), 1f),
                ObjectAnimator.ofFloat(layoutAuthRevealGroup, View.TRANSLATION_Y, layoutAuthRevealGroup.getTranslationY(), 0f)
        );
        revealSet.setStartDelay(INTRO_REVEAL_DELAY_MS);
        revealSet.setDuration(INTRO_REVEAL_DURATION_MS);
        revealSet.setInterpolator(easeOutCurve);

        AnimatorSet transitionAll = new AnimatorSet();
        transitionAll.playTogether(shrinkSet, glowFade, revealSet);
        transitionAll.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (isFinishing() || isDestroyed()) return;
                viewSplashGlow.setVisibility(View.GONE);
                setControlsEnabled(true);
            }
        });

        activeIntroAnimator = transitionAll;
        transitionAll.start();
    }

    private void showSettledAuthState() {
        introTransitionStarted = true;
        viewSplashGlow.setVisibility(View.GONE);
        cardLoginHeroLogo.setTranslationY(0f);
        cardLoginHeroLogo.setScaleX(1f);
        cardLoginHeroLogo.setScaleY(1f);
        cardLoginHeroLogo.setAlpha(1f);
        layoutAuthRevealGroup.setAlpha(1f);
        layoutAuthRevealGroup.setTranslationY(0f);
        setControlsEnabled(true);
    }

    private boolean areAnimationsEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            boolean animatorsOn = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || ValueAnimator.areAnimatorsEnabled();
            return scale > 0f && animatorsOn;
        } catch (Exception e) {
            return true;
        }
    }

    private void switchAuthMode(boolean registerMode, boolean animate) {
        if (isRegisterMode == registerMode) return;
        isRegisterMode = registerMode;

        if (animate && areAnimationsEnabled()) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(240L);
            transition.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
            TransitionManager.beginDelayedTransition(cardAuthForm, transition);
        }

        int primaryColor = ContextCompat.getColor(this, R.color.arena_primary);
        int secondaryColor = ContextCompat.getColor(this, R.color.arena_text_secondary);

        if (isRegisterMode) {
            btnTabRegister.setBackgroundResource(R.drawable.bg_segment_active);
            btnTabRegister.setTextColor(primaryColor);
            btnTabLogin.setBackground(null);
            btnTabLogin.setTextColor(secondaryColor);

            tvAuthCardHeading.setText("Tạo tài khoản mới");
            tilDisplayName.setVisibility(View.VISIBLE);
            layoutLoginOptionsRow.setVisibility(View.GONE);
            btnLoginSubmit.setText("Tạo Tài Khoản");
            btnGoRegister.setText("Đã có tài khoản? Quay lại đăng nhập");
        } else {
            btnTabLogin.setBackgroundResource(R.drawable.bg_segment_active);
            btnTabLogin.setTextColor(primaryColor);
            btnTabRegister.setBackground(null);
            btnTabRegister.setTextColor(secondaryColor);

            tvAuthCardHeading.setText("Chào mừng trở lại");
            tilDisplayName.setVisibility(View.GONE);
            layoutLoginOptionsRow.setVisibility(View.VISIBLE);
            btnLoginSubmit.setText("Đăng Nhập");
            btnGoRegister.setText("Chưa có tài khoản? Đăng ký ngay");
        }

        edtDisplayName.setError(null);
        edtEmail.setError(null);
        edtPassword.setError(null);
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

    private void attemptEmailRegister() {
        String displayName = edtDisplayName.getText() != null
                ? edtDisplayName.getText().toString().trim() : "";
        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (displayName.length() < 2) {
            edtDisplayName.setError("Tên hiển thị phải từ 2 ký tự trở lên");
            return;
        }
        if (!QuizValidator.isValidEmail(email)) {
            edtEmail.setError("Vui lòng nhập email hợp lệ");
            return;
        }
        if (password.length() < 6) {
            edtPassword.setError("Mật khẩu phải từ 6 ký tự trở lên");
            return;
        }

        setLoading(true);
        SocialAuthHelper.registerWithEmail(
                this, email, password, displayName, createAuthCallback("Đăng ký"));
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

    private void setControlsEnabled(boolean enabled) {
        if (authControls != null) {
            for (View control : authControls) {
                if (control != null) control.setEnabled(enabled);
            }
        }
    }

    private void setLoading(boolean loading) {
        if (progressBar != null) {
            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        setControlsEnabled(!loading);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        facebookCallbackManager.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onDestroy() {
        if (pendingShrinkRunnable != null) {
            mainHandler.removeCallbacks(pendingShrinkRunnable);
            pendingShrinkRunnable = null;
        }
        if (activeIntroAnimator != null) {
            activeIntroAnimator.cancel();
            activeIntroAnimator = null;
        }
        if (googleSignInCancellationSignal != null) {
            googleSignInCancellationSignal.cancel();
        }
        super.onDestroy();
    }
}
