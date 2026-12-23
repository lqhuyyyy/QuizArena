package com.nt118.quizarena.ui.auth;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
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
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.button.MaterialButton;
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
 * Luồng mở đầu chuẩn thiết kế VID_THAM_KHAO.mp4:
 * 1. Logo Splash mở màn ngắn -> 2. Onboarding 3D Hero ("Bắt đầu ngay") ->
 * 3. Mascot 3D + Tấm thẻ trắng bo 32dp Đăng nhập / Đăng ký (Email, Google, Facebook & Khách).
 */
public class LoginActivity extends AppCompatActivity {

    public static final String EXTRA_SKIP_ONBOARDING = "EXTRA_SKIP_ONBOARDING";
    public static final String EXTRA_FORCE_LOGIN_SCREEN = "EXTRA_FORCE_LOGIN_SCREEN";

    private View rootLoginFrame;
    private View layoutSplashOverlay;
    private View cardSplashLogo;
    private View layoutOnboardingHero;
    private View ivOnboardingHero;
    private View layoutOnboardingFooter;
    private View layoutLoginStage;
    private View ivLoginMascotBanner;
    private View cardLoginMiniLogo;
    private ViewGroup cardLoginSheet;

    private TextView tvAuthCardHeading;
    private TextView tvAuthCardSubtitle;
    private View boxInputName;
    private View boxInputEmail;
    private View boxInputPassword;
    private EditText edtDisplayName;
    private EditText edtEmail;
    private EditText edtPassword;
    private ImageButton btnTogglePassword;
    private View layoutLoginOptionsRow;
    private CheckBox cbRememberLogin;
    private MaterialButton btnLoginSubmit;
    private TextView btnGoRegister;
    private TextView btnBrowseAsGuest;
    private ProgressBar progressBar;
    private View[] authControls;

    private boolean isRegisterMode = false;
    private boolean passwordVisible = false;
    private boolean splashDismissed = false;
    private boolean facebookCallbackRegistered = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSplashRunnable;

    private SessionManager sessionManager;
    private CredentialManager credentialManager;
    private CallbackManager facebookCallbackManager;
    private CancellationSignal googleSignInCancellationSignal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        boolean forceLoginScreen = getIntent().getBooleanExtra(EXTRA_FORCE_LOGIN_SCREEN, false);
        if (savedInstanceState == null && !forceLoginScreen) {
            UserProfile restoredUser = SocialAuthHelper.restoreSavedSession(this);
            if (restoredUser != null) {
                Intent mainIntent = new Intent(this, MainActivity.class);
                mainIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(mainIntent);
                overridePendingTransition(0, 0);
                finish();
                return;
            }
        }

        setContentView(R.layout.activity_login);

        credentialManager = CredentialManager.create(getApplicationContext());
        facebookCallbackManager = CallbackManager.Factory.create();

        bindViews();
        enableEdgeToEdgeStatusBar();
        setupListeners();
        ensureFacebookSdkInitialized();
        restoreRememberedEmail();
        updateRegisterToggleText();

        boolean skipOnboarding = getIntent().getBooleanExtra(EXTRA_SKIP_ONBOARDING, false);
        if (savedInstanceState == null && !skipOnboarding && areAnimationsEnabled()) {
            playLogoSplashToOnboarding();
        } else {
            layoutSplashOverlay.setVisibility(View.GONE);
            layoutOnboardingHero.setVisibility(View.GONE);
            layoutLoginStage.setVisibility(View.VISIBLE);
        }
    }

    private void bindViews() {
        rootLoginFrame = findViewById(R.id.rootLoginFrame);
        layoutSplashOverlay = findViewById(R.id.layoutSplashOverlay);
        cardSplashLogo = findViewById(R.id.cardSplashLogo);
        layoutOnboardingHero = findViewById(R.id.layoutOnboardingHero);
        ivOnboardingHero = findViewById(R.id.ivOnboardingHero);
        layoutOnboardingFooter = findViewById(R.id.layoutOnboardingFooter);
        layoutLoginStage = findViewById(R.id.layoutLoginStage);
        ivLoginMascotBanner = findViewById(R.id.ivLoginMascotBanner);
        cardLoginMiniLogo = findViewById(R.id.cardLoginMiniLogo);
        cardLoginSheet = findViewById(R.id.cardLoginSheet);

        tvAuthCardHeading = findViewById(R.id.tvAuthCardHeading);
        tvAuthCardSubtitle = findViewById(R.id.tvAuthCardSubtitle);
        boxInputName = findViewById(R.id.boxInputName);
        boxInputEmail = findViewById(R.id.boxInputEmail);
        boxInputPassword = findViewById(R.id.boxInputPassword);
        edtDisplayName = findViewById(R.id.edtLoginDisplayName);
        edtEmail = findViewById(R.id.edtLoginEmail);
        edtPassword = findViewById(R.id.edtLoginPassword);
        btnTogglePassword = findViewById(R.id.btnTogglePasswordVisibility);
        layoutLoginOptionsRow = findViewById(R.id.layoutLoginOptionsRow);
        cbRememberLogin = findViewById(R.id.cbRememberLogin);
        btnLoginSubmit = findViewById(R.id.btnLoginSubmit);
        btnGoRegister = findViewById(R.id.btnGoRegister);
        btnBrowseAsGuest = findViewById(R.id.btnBrowseAsGuest);
        progressBar = findViewById(R.id.loginProgressBar);

        authControls = new View[]{
                btnLoginSubmit,
                findViewById(R.id.btnGoogleSignIn),
                findViewById(R.id.btnFacebookSignIn),
                btnGoRegister,
                btnBrowseAsGuest,
                findViewById(R.id.tvForgotPassword)
        };
    }

    private void enableEdgeToEdgeStatusBar() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean isNight = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!isNight);
            controller.setAppearanceLightNavigationBars(!isNight);
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootLoginFrame, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            int dp24 = dp(24);
            layoutOnboardingFooter.setPadding(dp24, 0, dp24, dp(28) + sys.bottom);
            cardLoginSheet.setPadding(dp24, dp(24), dp24, dp(24) + sys.bottom);
            if (cardLoginMiniLogo.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) cardLoginMiniLogo.getLayoutParams();
                lp.topMargin = dp(14) + sys.top;
                cardLoginMiniLogo.setLayoutParams(lp);
            }
            return insets;
        });
    }

    private void setupListeners() {
        bindInputFocusHighlight(edtDisplayName, boxInputName);
        bindInputFocusHighlight(edtEmail, boxInputEmail);
        bindInputFocusHighlight(edtPassword, boxInputPassword);

        findViewById(R.id.btnGetStarted).setOnClickListener(v -> transitionOnboardingToLogin());
        layoutSplashOverlay.setOnClickListener(v -> revealOnboardingFromSplash());

        btnTogglePassword.setOnClickListener(v -> {
            passwordVisible = !passwordVisible;
            int cursor = edtPassword.getSelectionEnd();
            if (passwordVisible) {
                edtPassword.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                btnTogglePassword.setColorFilter(ContextCompat.getColor(this, R.color.brand_coral));
            } else {
                edtPassword.setTransformationMethod(PasswordTransformationMethod.getInstance());
                btnTogglePassword.setColorFilter(ContextCompat.getColor(this, R.color.ink_muted));
            }
            if (cursor >= 0) {
                edtPassword.setSelection(cursor);
            }
        });

        btnGoRegister.setOnClickListener(v -> switchAuthMode(!isRegisterMode, true));
        btnBrowseAsGuest.setOnClickListener(v -> continueAsGuest());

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

    private void bindInputFocusHighlight(EditText editText, View container) {
        editText.setOnFocusChangeListener((v, hasFocus) -> container.setActivated(hasFocus));
    }

    /** Pha 1: Màn hình trống với logo Quiz Arena bật đàn hồi rồi chuyển mượt sang Onboarding 3D Hero. */
    private void playLogoSplashToOnboarding() {
        layoutOnboardingHero.setVisibility(View.VISIBLE);
        layoutOnboardingHero.setAlpha(1f);
        layoutSplashOverlay.setVisibility(View.VISIBLE);
        layoutSplashOverlay.setAlpha(1f);

        cardSplashLogo.setScaleX(0.75f);
        cardSplashLogo.setScaleY(0.75f);
        cardSplashLogo.setAlpha(0f);

        AnimatorSet pop = new AnimatorSet();
        pop.playTogether(
                ObjectAnimator.ofFloat(cardSplashLogo, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(cardSplashLogo, View.SCALE_X, 0.75f, 1.05f),
                ObjectAnimator.ofFloat(cardSplashLogo, View.SCALE_Y, 0.75f, 1.05f)
        );
        pop.setDuration(520L);
        pop.setInterpolator(new OvershootInterpolator(1.15f));
        pop.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (isFinishing() || isDestroyed() || splashDismissed) return;
                pendingSplashRunnable = LoginActivity.this::revealOnboardingFromSplash;
                mainHandler.postDelayed(pendingSplashRunnable, 720L);
            }
        });
        pop.start();
    }

    private void revealOnboardingFromSplash() {
        if (splashDismissed || isFinishing() || isDestroyed()) return;
        splashDismissed = true;
        if (pendingSplashRunnable != null) {
            mainHandler.removeCallbacks(pendingSplashRunnable);
            pendingSplashRunnable = null;
        }

        PathInterpolator decel = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        ivOnboardingHero.setScaleX(1.06f);
        ivOnboardingHero.setScaleY(1.06f);
        layoutOnboardingFooter.setTranslationY(dp(28));
        layoutOnboardingFooter.setAlpha(0f);

        cardSplashLogo.animate()
                .scaleX(0.55f)
                .scaleY(0.55f)
                .translationY(-dp(90))
                .alpha(0f)
                .setDuration(480L)
                .setInterpolator(decel)
                .start();

        layoutSplashOverlay.animate()
                .alpha(0f)
                .setDuration(460L)
                .setInterpolator(decel)
                .withEndAction(() -> layoutSplashOverlay.setVisibility(View.GONE))
                .start();

        ivOnboardingHero.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(640L)
                .setInterpolator(decel)
                .start();

        layoutOnboardingFooter.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(160L)
                .setDuration(520L)
                .setInterpolator(decel)
                .start();
    }

    /** Pha 2: Nhấn "Bắt đầu ngay" -> chuyển mượt từ Onboarding Hero sang Mascot 3D + Tấm thẻ Đăng nhập. */
    private void transitionOnboardingToLogin() {
        if (!areAnimationsEnabled()) {
            layoutOnboardingHero.setVisibility(View.GONE);
            layoutLoginStage.setVisibility(View.VISIBLE);
            return;
        }
        PathInterpolator decel = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        PathInterpolator accel = new PathInterpolator(0.4f, 0f, 1f, 1f);
        float sheetOffsetPx = dp(52);

        layoutLoginStage.setVisibility(View.VISIBLE);
        layoutLoginStage.setAlpha(0f);
        ivLoginMascotBanner.setScaleX(1.07f);
        ivLoginMascotBanner.setScaleY(1.07f);
        cardLoginSheet.setTranslationY(sheetOffsetPx);

        layoutOnboardingHero.animate()
                .alpha(0f)
                .scaleX(1.04f)
                .scaleY(1.04f)
                .setDuration(300L)
                .setInterpolator(accel)
                .withEndAction(() -> layoutOnboardingHero.setVisibility(View.GONE))
                .start();

        AnimatorSet enter = new AnimatorSet();
        enter.playTogether(
                ObjectAnimator.ofFloat(layoutLoginStage, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(ivLoginMascotBanner, View.SCALE_X, 1.07f, 1f),
                ObjectAnimator.ofFloat(ivLoginMascotBanner, View.SCALE_Y, 1.07f, 1f),
                ObjectAnimator.ofFloat(cardLoginSheet, View.TRANSLATION_Y, sheetOffsetPx, 0f)
        );
        enter.setStartDelay(100L);
        enter.setDuration(520L);
        enter.setInterpolator(decel);
        enter.start();
    }

    private void switchAuthMode(boolean registerMode, boolean animate) {
        if (isRegisterMode == registerMode) return;
        isRegisterMode = registerMode;

        if (animate && areAnimationsEnabled()) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(310L);
            transition.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
            TransitionManager.beginDelayedTransition(cardLoginSheet, transition);
        }

        if (isRegisterMode) {
            tvAuthCardHeading.setText("Create Account");
            tvAuthCardSubtitle.setText("Tạo tài khoản mới để lưu điểm XP & thi đấu trực tuyến.");
            boxInputName.setVisibility(View.VISIBLE);
            layoutLoginOptionsRow.setVisibility(View.GONE);
            btnLoginSubmit.setText("Tạo Tài Khoản");
        } else {
            tvAuthCardHeading.setText("Welcome Back");
            tvAuthCardSubtitle.setText("Đăng nhập để tiếp tục hành trình ôn tập & thi đấu.");
            boxInputName.setVisibility(View.GONE);
            layoutLoginOptionsRow.setVisibility(View.VISIBLE);
            btnLoginSubmit.setText("Đăng Nhập");
        }
        updateRegisterToggleText();
        edtDisplayName.setError(null);
        edtEmail.setError(null);
        edtPassword.setError(null);
    }

    private void updateRegisterToggleText() {
        String prefix = isRegisterMode ? "Đã có tài khoản? " : "Chưa có tài khoản? ";
        String action = isRegisterMode ? "Đăng nhập" : "Đăng ký ngay";
        SpannableString span = new SpannableString(prefix + action);
        int inkPrimary = ContextCompat.getColor(this, R.color.ink_primary);
        span.setSpan(new ForegroundColorSpan(inkPrimary), prefix.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), prefix.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        btnGoRegister.setText(span);
    }

    private void continueAsGuest() {
        String guestUid = SocialAuthHelper.resolvePlayerUid(this);
        UserProfile guest = new UserProfile(guestUid, "", "Khách Quiz Arena", "guest", 0);
        guest.setAvatarUrl(com.nt118.quizarena.utils.AvatarHelper.pickRandomAvatarKey());
        sessionManager.setKeepSignedIn(false);
        sessionManager.saveUser(guest);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void restoreRememberedEmail() {
        UserProfile existingUser = sessionManager.getCurrentUser();
        boolean remember = getSharedPreferences("quizarena_login_prefs", MODE_PRIVATE)
                .getBoolean("remember_login", true);
        if (cbRememberLogin != null) {
            cbRememberLogin.setChecked(remember);
        }
        String savedIdentifier = getSharedPreferences("quizarena_login_prefs", MODE_PRIVATE)
                .getString("last_login_identifier", "");
        if (remember && savedIdentifier != null && !savedIdentifier.trim().isEmpty()) {
            edtEmail.setText(savedIdentifier.trim());
            return;
        }
        if (remember
                && existingUser != null
                && existingUser.getEmail() != null
                && !existingUser.getEmail().trim().isEmpty()
                && !"dev_mock".equals(existingUser.getAuthProvider())
                && !"guest".equals(existingUser.getAuthProvider())) {
            edtEmail.setText(QuizValidator.extractDisplayIdentifier(existingUser.getEmail()));
        }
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

    private void attemptEmailLogin() {
        String identifier = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (!QuizValidator.isValidEmailOrPhone(identifier)) {
            edtEmail.setError("Vui lòng nhập Email hoặc Số điện thoại hợp lệ");
            return;
        }
        if (password.length() < 6) {
            edtPassword.setError("Mật khẩu phải từ 6 ký tự trở lên");
            return;
        }

        boolean isPhone = !QuizValidator.isValidEmail(identifier);
        setLoading(true);
        SocialAuthHelper.signInWithEmailOrPhone(
                this, identifier, password, createAuthCallback(isPhone ? "SĐT" : "Email"));
    }

    private void attemptEmailRegister() {
        String displayName = edtDisplayName.getText() != null
                ? edtDisplayName.getText().toString().trim() : "";
        String identifier = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (displayName.length() < 2) {
            edtDisplayName.setError("Tên hiển thị phải từ 2 ký tự trở lên");
            return;
        }
        if (!QuizValidator.isValidEmailOrPhone(identifier)) {
            edtEmail.setError("Vui lòng nhập Email hoặc Số điện thoại hợp lệ");
            return;
        }
        if (password.length() < 6) {
            edtPassword.setError("Mật khẩu phải từ 6 ký tự trở lên");
            return;
        }

        setLoading(true);
        SocialAuthHelper.registerWithEmailOrPhone(
                this, identifier, password, displayName, createAuthCallback("Đăng ký"));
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
            // Dùng GetSignInWithGoogleOption (chuẩn Google cho nút bấm Sign in with Google)
            // để luôn mở bảng chọn tài khoản thay vì lỗi [28433] NoCredential trên máy ảo.
            GetSignInWithGoogleOption signInWithGoogleOption =
                    new GetSignInWithGoogleOption.Builder(webClientId).build();
            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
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
                            String rawMsg = error.getLocalizedMessage() != null ? error.getLocalizedMessage() : "";
                            if (rawMsg.contains("28433") || rawMsg.contains("NoCredential") || rawMsg.contains("matching credential")) {
                                showAuthError("Google",
                                        "Không tìm thấy tài khoản Google khả dụng (lỗi 28433). Hãy kiểm tra: (1) Đã đăng nhập Gmail trên CH Play của LDPlayer, (2) Đã thêm SHA-1 máy build vào Firebase Console.");
                            } else if (rawMsg.contains("16") || rawMsg.contains("DEVELOPER_ERROR") || rawMsg.contains("reauth")) {
                                showAuthError("Google",
                                        "Sai chứng chỉ SHA-1 hoặc cấu hình OAuth trên Firebase Console (" + rawMsg + ").");
                            } else {
                                showAuthError("Google", rawMsg);
                            }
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

    private boolean ensureFacebookSdkInitialized() {
        String appId = getString(R.string.facebook_app_id).trim();
        String clientToken = getString(R.string.facebook_client_token).trim();
        if ("000000000000000".equals(appId) || !appId.matches("\\d+")) {
            return false;
        }
        if (clientToken.isEmpty() || clientToken.startsWith("placeholder")) {
            return false;
        }
        try {
            FacebookSdk.setApplicationId(appId);
            FacebookSdk.setClientToken(clientToken);
            FacebookSdk.setAutoInitEnabled(true);
            if (!FacebookSdk.isInitialized()) {
                FacebookSdk.fullyInitialize();
            }
            if (!facebookCallbackRegistered) {
                registerFacebookCallback();
                facebookCallbackRegistered = true;
            }
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    private void beginFacebookSignIn() {
        if (!ensureFirebaseConfigured()) return;

        if (!ensureFacebookSdkInitialized()) {
            Toast.makeText(this, "Chưa cấu hình đầy đủ Facebook App ID / Client Token trong strings.xml.", Toast.LENGTH_LONG).show();
            return;
        }

        try {
            setLoading(true);
            // Dùng API mới của Facebook SDK 17 gắn trực tiếp ActivityResultRegistryOwner + CallbackManager
            LoginManager.getInstance().logIn(
                    this, facebookCallbackManager, Arrays.asList("public_profile", "email"));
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
                boolean isSocialOrRegister = "Google".equals(provider)
                        || "Facebook".equals(provider)
                        || "Đăng ký".equals(provider);
                boolean remember = isSocialOrRegister || cbRememberLogin == null || cbRememberLogin.isChecked();
                String typedIdentifier = edtEmail.getText() != null ? edtEmail.getText().toString().trim() : "";
                String identifierToSave = !typedIdentifier.isEmpty()
                        ? typedIdentifier
                        : (profile.getPhoneNumber() != null && !profile.getPhoneNumber().isEmpty()
                                ? profile.getPhoneNumber()
                                : profile.getEmail());
                getSharedPreferences("quizarena_login_prefs", MODE_PRIVATE)
                        .edit()
                        .putBoolean("remember_login", remember)
                        .putString("last_login_identifier", remember && identifierToSave != null ? identifierToSave : "")
                        .apply();
                sessionManager.setKeepSignedIn(remember);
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
            String candidate = edtEmail.getText().toString().trim();
            if (QuizValidator.isValidEmail(candidate)) {
                input.setText(candidate);
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Khôi phục mật khẩu")
                .setMessage("Nhập địa chỉ Email đã đăng ký để nhận liên kết đặt lại mật khẩu (tài khoản đăng ký bằng SĐT không gửi qua email).")
                .setView(input)
                .setPositiveButton("Gửi email", (dialog, which) -> {
                    String resetEmail = input.getText().toString().trim();
                    if (!QuizValidator.isValidEmail(resetEmail)) {
                        Toast.makeText(this, "Vui lòng nhập địa chỉ Email hợp lệ.", Toast.LENGTH_SHORT).show();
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
                if (control != null) control.setEnabled(!loading);
            }
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        facebookCallbackManager.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onDestroy() {
        if (pendingSplashRunnable != null) {
            mainHandler.removeCallbacks(pendingSplashRunnable);
            pendingSplashRunnable = null;
        }
        if (googleSignInCancellationSignal != null) {
            googleSignInCancellationSignal.cancel();
        }
        super.onDestroy();
    }
}
