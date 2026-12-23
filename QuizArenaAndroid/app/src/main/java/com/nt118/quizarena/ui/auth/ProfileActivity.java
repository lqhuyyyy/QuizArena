package com.nt118.quizarena.ui.auth;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.nt118.quizarena.R;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.ThemeAtmosphereView;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.AvatarHelper;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn hình Cài đặt & Quản lý Tài khoản (tham khảo chuẩn Quizizz Settings + UI/UX Pro Max):
 * - Nhóm Hồ sơ: Avatar con vật (12 preset lưu tức thì), Tên tài khoản, Tên, Lớp, Số điện thoại, Ngôn ngữ
 * - Nhóm Cài đặt trò chơi: Đọc to (TTS), Nhạc nền, Hiệu ứng âm thanh, Meme, Bộ chọn 5 Chủ đề trực quan
 * - Nhóm Cài đặt tài khoản: Đổi mật khẩu, Đặt lại mật khẩu, Tự động giữ phiên, Máy chủ Backend, Bộ nhớ Offline
 */
public class ProfileActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private OfflineQuizDbHelper offlineDbHelper;
    private View bottomDockView;

    private MaterialCardView cardHeroAvatar;
    private TextView tvAvatarInitial;
    private ImageView ivAvatarPhoto;
    private TextView tvDisplayName;
    private TextView tvContact;
    private TextView tvProviderBadge;
    private TextView tvStatXp;
    private TextView tvStatMatches;
    private TextView tvStatOffline;
    private View cardGuestUpgrade;
    private LinearLayout layoutAvatarPickerRow;

    private TextView tvRowUsernameValue;
    private TextView tvRowNameValue;
    private TextView tvRowClassValue;
    private TextView tvRowPhoneValue;
    private TextView tvRowLanguageValue;

    private MaterialSwitch switchReadAloud;
    private MaterialSwitch switchBgMusic;
    private MaterialSwitch switchSfx;
    private MaterialSwitch switchMeme;
    private MaterialCardView cardThemePreviewSelector;
    private ThemeAtmosphereView atmosphereProfilePreview;
    private MaterialCardView cardProfileThemeIconBox;
    private ImageView ivProfileThemeIcon;
    private TextView tvProfileThemeName;
    private TextView tvProfileThemeTag;
    private ImageView ivProfileThemeEdit;

    private View cardSecuritySection;
    private TextView tvSecurityHint;
    private MaterialButton btnChangePassword;
    private MaterialButton btnSendResetEmail;
    private MaterialSwitch switchKeepSignedIn;
    private TextView tvServerUrl;
    private TextView tvOfflineSummary;
    private MaterialButton btnDeleteAccount;

    private String selectedAvatarKey = "";
    private boolean bindingSwitches = false;
    private final ExecutorService avatarExecutor = Executors.newSingleThreadExecutor();
    private GameExperienceHelper previewAudioHelper;
    private static boolean pendingBgmPreview = false;

    private final ActivityResultLauncher<String> pickAvatarPhotoLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onGalleryPhotoPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        sessionManager = new SessionManager(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);
        previewAudioHelper = new GameExperienceHelper(this);

        bindViews();
        setupListeners();
        BottomNavHelper.setup(this, bottomDockView, R.id.nav_profile);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavHelper.select(bottomDockView, R.id.nav_profile);
        renderAccountState();
        ThemeBinder.applyOrRecreateIfChanged(this);
        loadRemoteStats();
        if (pendingBgmPreview) {
            pendingBgmPreview = false;
            if (sessionManager.isBgMusicEnabled() && previewAudioHelper != null) {
                previewAudioHelper.previewThemeMusic(sessionManager.getGameThemeId(), 7000L);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (previewAudioHelper != null) {
            previewAudioHelper.stopBackgroundMusic();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (previewAudioHelper != null) {
            previewAudioHelper.release();
        }
        avatarExecutor.shutdownNow();
    }

    private void onGalleryPhotoPicked(Uri uri) {
        if (uri == null) return;
        Toast.makeText(this, "Đang cập nhật ảnh đại diện...", Toast.LENGTH_SHORT).show();
        avatarExecutor.execute(() -> {
            String photoKey = AvatarHelper.encodeUriToPhotoKey(this, uri);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (photoKey == null) {
                    Toast.makeText(this, "Không đọc được ảnh từ thư viện.", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedAvatarKey = photoKey;
                String uid = SocialAuthHelper.resolvePlayerUid(this);
                AvatarHelper.bindAvatar(tvAvatarInitial, ivAvatarPhoto, cardHeroAvatar,
                        selectedAvatarKey, uid, sessionManager.isDarkMode());
                renderAvatarPicker();

                UserProfile cur = sessionManager.getCurrentUser();
                String curName = SocialAuthHelper.resolveDisplayName(this);
                String curPhone = cur != null && cur.getPhoneNumber() != null ? cur.getPhoneNumber() : "";
                SocialAuthHelper.updateUserProfile(this, curName, curPhone, selectedAvatarKey,
                        new SocialAuthHelper.AuthResultCallback() {
                            @Override
                            public void onSuccess(UserProfile profile) {
                                if (!isFinishing()) {
                                    Toast.makeText(ProfileActivity.this, "Đã đổi ảnh đại diện từ thư viện!", Toast.LENGTH_SHORT).show();
                                }
                            }

                            @Override
                            public void onError(String message) {
                                if (!isFinishing()) {
                                    Toast.makeText(ProfileActivity.this, "Đã lưu ảnh trên máy.", Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
            });
        });
    }

    private void bindViews() {
        bottomDockView = findViewById(R.id.bottomNavView);
        cardHeroAvatar = findViewById(R.id.cardProfileHeroAvatar);
        tvAvatarInitial = findViewById(R.id.tvProfileAvatarInitial);
        ivAvatarPhoto = findViewById(R.id.ivProfileAvatarPhoto);
        tvDisplayName = findViewById(R.id.tvProfileDisplayName);
        tvContact = findViewById(R.id.tvProfileContact);
        tvProviderBadge = findViewById(R.id.tvProfileProviderBadge);
        tvStatXp = findViewById(R.id.tvProfileStatXp);
        tvStatMatches = findViewById(R.id.tvProfileStatMatches);
        tvStatOffline = findViewById(R.id.tvProfileStatOffline);
        cardGuestUpgrade = findViewById(R.id.cardGuestUpgrade);
        layoutAvatarPickerRow = findViewById(R.id.layoutAvatarPickerRow);

        tvRowUsernameValue = findViewById(R.id.tvRowUsernameValue);
        tvRowNameValue = findViewById(R.id.tvRowNameValue);
        tvRowClassValue = findViewById(R.id.tvRowClassValue);
        tvRowPhoneValue = findViewById(R.id.tvRowPhoneValue);
        tvRowLanguageValue = findViewById(R.id.tvRowLanguageValue);

        switchReadAloud = findViewById(R.id.switchGameReadAloud);
        switchBgMusic = findViewById(R.id.switchGameBgMusic);
        switchSfx = findViewById(R.id.switchGameSfx);
        switchMeme = findViewById(R.id.switchGameMeme);
        cardThemePreviewSelector = findViewById(R.id.cardThemePreviewSelector);
        atmosphereProfilePreview = findViewById(R.id.atmosphereProfilePreview);
        cardProfileThemeIconBox = findViewById(R.id.cardProfileThemeIconBox);
        ivProfileThemeIcon = findViewById(R.id.ivProfileThemeIcon);
        tvProfileThemeName = findViewById(R.id.tvProfileThemeName);
        tvProfileThemeTag = findViewById(R.id.tvProfileThemeTag);
        ivProfileThemeEdit = findViewById(R.id.ivProfileThemeEdit);

        cardSecuritySection = findViewById(R.id.cardSecuritySection);
        tvSecurityHint = findViewById(R.id.tvSecurityHint);
        btnChangePassword = findViewById(R.id.btnChangePassword);
        btnSendResetEmail = findViewById(R.id.btnSendResetEmail);
        switchKeepSignedIn = findViewById(R.id.switchProfileKeepSignedIn);
        tvServerUrl = findViewById(R.id.tvProfileServerUrl);
        tvOfflineSummary = findViewById(R.id.tvProfileOfflineSummary);
        btnDeleteAccount = findViewById(R.id.btnProfileDeleteAccount);

        atmosphereProfilePreview.setMiniPreviewMode(true);
    }

    private void setupListeners() {
        cardHeroAvatar.setOnClickListener(v -> pickAvatarPhotoLauncher.launch("image/*"));
        findViewById(R.id.btnGuestGoLogin).setOnClickListener(v -> openLoginScreen(true));

        // Nhóm Hồ sơ: bấm từng hàng để chỉnh sửa nhanh
        findViewById(R.id.rowProfileUsername).setOnClickListener(v -> showEditUsernameDialog());
        findViewById(R.id.rowProfileName).setOnClickListener(v -> showEditDisplayNameDialog());
        findViewById(R.id.rowProfileClass).setOnClickListener(v -> showEditClassDialog());
        findViewById(R.id.rowProfilePhone).setOnClickListener(v -> showEditPhoneDialog());
        findViewById(R.id.rowProfileLanguage).setOnClickListener(v -> showLanguagePickerDialog());

        // Nhóm Cài đặt trò chơi
        switchReadAloud.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            sessionManager.setReadAloudEnabled(checked);
            Toast.makeText(this, checked ? "Đã bật Đọc to câu hỏi." : "Đã tắt Đọc to.", Toast.LENGTH_SHORT).show();
        });
        switchBgMusic.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            sessionManager.setBgMusicEnabled(checked);
            if (previewAudioHelper != null) {
                if (checked) {
                    String activeThemeId = sessionManager.getGameThemeId();
                    previewAudioHelper.previewThemeMusic(activeThemeId, 7000L);
                    Toast.makeText(this, "Nhạc nền: " + GameExperienceHelper.resolveThemeBgmTitle(activeThemeId),
                            Toast.LENGTH_SHORT).show();
                } else {
                    previewAudioHelper.stopBackgroundMusic();
                }
            }
        });
        switchSfx.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            sessionManager.setSfxEnabled(checked);
        });
        switchMeme.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            sessionManager.setMemeEnabled(checked);
        });
        cardThemePreviewSelector.setOnClickListener(v -> showThemePickerBottomSheet());

        // Nhóm Cài đặt tài khoản
        btnChangePassword.setOnClickListener(v -> showChangePasswordDialog());
        btnSendResetEmail.setOnClickListener(v -> SocialAuthHelper.sendPasswordResetForCurrentUser(
                this,
                new SocialAuthHelper.SimpleCallback() {
                    @Override
                    public void onSuccess(String message) {
                        if (!isFinishing()) Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isFinishing()) Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                }));

        switchKeepSignedIn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingSwitches) return;
            sessionManager.setKeepSignedIn(isChecked);
            Toast.makeText(this,
                    isChecked ? "Đã bật tự động giữ phiên đăng nhập." : "Đã tắt giữ phiên tự động.",
                    Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnEditServerUrl).setOnClickListener(v -> showEditServerUrlDialog());
        findViewById(R.id.btnClearOfflineCache).setOnClickListener(v -> confirmClearOfflineCache());
        findViewById(R.id.btnProfileLogout).setOnClickListener(v -> confirmLogout());
        btnDeleteAccount.setOnClickListener(v -> confirmDeleteAccount());
    }

    private void renderAccountState() {
        UserProfile user = sessionManager.getCurrentUser();
        String uid = SocialAuthHelper.resolvePlayerUid(this);
        String name = SocialAuthHelper.resolveDisplayName(this);
        String provider = user != null && user.getAuthProvider() != null
                ? user.getAuthProvider().toLowerCase(Locale.US) : "guest";
        boolean isGuest = "guest".equals(provider) || uid.startsWith("guest_");
        boolean isSocial = "google".equals(provider) || "facebook".equals(provider);

        selectedAvatarKey = AvatarHelper.resolveStoredAvatarKey(this);
        AvatarHelper.bindAvatar(tvAvatarInitial, ivAvatarPhoto, cardHeroAvatar,
                selectedAvatarKey, uid, sessionManager.isDarkMode());
        renderAvatarPicker();

        tvDisplayName.setText(name);
        tvProviderBadge.setText(resolveProviderLabel(provider));

        String email = user != null && user.getEmail() != null ? user.getEmail().trim() : "";
        String phone = user != null && user.getPhoneNumber() != null ? user.getPhoneNumber().trim() : "";
        if (!email.isEmpty() && !phone.isEmpty()) {
            tvContact.setText(email + " · " + phone);
        } else if (!email.isEmpty()) {
            tvContact.setText(email);
        } else if (!phone.isEmpty()) {
            tvContact.setText(phone);
        } else {
            tvContact.setText(isGuest ? "Chế độ dùng thử trên thiết bị" : "UID: " + uid);
        }

        // Cập nhật giá trị nhóm Hồ sơ
        tvRowUsernameValue.setText(sessionManager.getUsername());
        tvRowNameValue.setText(name);
        String cls = sessionManager.getClassName();
        tvRowClassValue.setText(cls.isEmpty() ? "Chưa cập nhật" : cls);
        tvRowPhoneValue.setText(phone.isEmpty() ? "Chưa liên kết" : phone);
        tvRowLanguageValue.setText(sessionManager.getLanguage());

        cardGuestUpgrade.setVisibility(isGuest ? View.VISIBLE : View.GONE);
        btnDeleteAccount.setVisibility(isGuest ? View.GONE : View.VISIBLE);

        if (isGuest) {
            cardSecuritySection.setVisibility(View.GONE);
        } else {
            cardSecuritySection.setVisibility(View.VISIBLE);
            if (isSocial) {
                tvSecurityHint.setText("Tài khoản " + resolveProviderLabel(provider)
                        + " quản lý mật khẩu tại nhà cung cấp.");
                tvSecurityHint.setVisibility(View.VISIBLE);
                btnChangePassword.setVisibility(View.GONE);
                btnSendResetEmail.setVisibility(View.GONE);
            } else {
                tvSecurityHint.setVisibility(View.GONE);
                btnChangePassword.setVisibility(View.VISIBLE);
                boolean hasRealEmail = !email.isEmpty() && QuizValidator.isValidEmail(email);
                btnSendResetEmail.setVisibility(hasRealEmail ? View.VISIBLE : View.GONE);
            }
        }

        bindingSwitches = true;
        switchReadAloud.setChecked(sessionManager.isReadAloudEnabled());
        switchBgMusic.setChecked(sessionManager.isBgMusicEnabled());
        switchSfx.setChecked(sessionManager.isSfxEnabled());
        switchMeme.setChecked(sessionManager.isMemeEnabled());
        switchKeepSignedIn.setChecked(sessionManager.isKeepSignedIn());
        bindingSwitches = false;

        renderThemePreviewCard(QuizThemeCatalog.resolve(sessionManager.getGameThemeId(), sessionManager.isDarkMode()));

        tvServerUrl.setText(sessionManager.getServerUrl());
        int offlineCount = offlineDbHelper.getAllOfflineQuizzes(uid).size();
        tvStatOffline.setText(String.valueOf(offlineCount));
        tvOfflineSummary.setText("Đang lưu " + offlineCount + " bộ đề trên thiết bị");
    }

    private void renderThemePreviewCard(QuizThemeCatalog.QuizTheme theme) {
        atmosphereProfilePreview.setTheme(theme);
        ivProfileThemeIcon.setImageResource(theme.iconRes);
        tvProfileThemeName.setText(theme.name);
        tvProfileThemeTag.setText(theme.tag + " · ♪ " + GameExperienceHelper.resolveThemeBgmTitle(theme.id));

        if (theme.atmospheric) {
            cardThemePreviewSelector.setStrokeColor(theme.cardStrokeColor);
            cardProfileThemeIconBox.setCardBackgroundColor(theme.pillSurfaceColor);
            cardProfileThemeIconBox.setStrokeColor(theme.cardStrokeColor);
            ivProfileThemeIcon.setImageTintList(ColorStateList.valueOf(theme.textPrimaryColor));
            tvProfileThemeName.setTextColor(theme.textPrimaryColor);
            tvProfileThemeTag.setTextColor(theme.textSecondaryColor);
            ivProfileThemeEdit.setImageTintList(ColorStateList.valueOf(theme.textPrimaryColor));
        } else {
            int stroke = ContextCompat.getColor(this, R.color.surface_card_stroke);
            int pillBg = ContextCompat.getColor(this, R.color.surface_card_soft);
            int primary = ContextCompat.getColor(this, R.color.ink_primary);
            int muted = ContextCompat.getColor(this, R.color.ink_muted);
            cardThemePreviewSelector.setStrokeColor(stroke);
            cardProfileThemeIconBox.setCardBackgroundColor(pillBg);
            cardProfileThemeIconBox.setStrokeColor(stroke);
            ivProfileThemeIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_coral)));
            tvProfileThemeName.setTextColor(primary);
            tvProfileThemeTag.setTextColor(muted);
            ivProfileThemeEdit.setImageTintList(ColorStateList.valueOf(primary));
        }
    }

    private void showThemePickerBottomSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_theme_picker, null);
        sheet.setContentView(content);

        content.findViewById(R.id.btnCloseThemeSheet).setOnClickListener(v -> sheet.dismiss());
        LinearLayout container = content.findViewById(R.id.layoutThemeOptionContainer);
        String activeId = sessionManager.getGameThemeId();

        boolean darkMode = sessionManager.isDarkMode();
        for (QuizThemeCatalog.QuizTheme theme : QuizThemeCatalog.getAllThemes(darkMode)) {
            View row = LayoutInflater.from(this).inflate(R.layout.item_theme_option, container, false);
            MaterialCardView cardRoot = row.findViewById(R.id.cardThemeOptionRoot);
            ThemeAtmosphereView atmo = row.findViewById(R.id.atmosphereThemeOption);
            MaterialCardView badge = row.findViewById(R.id.cardThemeOptionBadge);
            ImageView icon = row.findViewById(R.id.ivThemeOptionIcon);
            TextView tvName = row.findViewById(R.id.tvThemeOptionName);
            TextView tvTag = row.findViewById(R.id.tvThemeOptionTag);
            MaterialCardView checkCard = row.findViewById(R.id.cardThemeSelectedCheck);
            ImageView ivCheck = row.findViewById(R.id.ivThemeSelectedCheckIcon);

            boolean selected = theme.id.equals(activeId);
            atmo.setMiniPreviewMode(true);
            atmo.setTheme(theme);
            icon.setImageResource(theme.iconRes);
            tvName.setText(theme.name);
            tvTag.setText(theme.tag + " · ♪ " + GameExperienceHelper.resolveThemeBgmTitle(theme.id));

            if (theme.atmospheric) {
                badge.setCardBackgroundColor(theme.pillSurfaceColor);
                badge.setStrokeColor(theme.cardStrokeColor);
                icon.setImageTintList(ColorStateList.valueOf(theme.textPrimaryColor));
                tvName.setTextColor(theme.textPrimaryColor);
                tvTag.setTextColor(theme.textSecondaryColor);
                cardRoot.setStrokeColor(selected ? theme.accentColor : theme.cardStrokeColor);
                cardRoot.setStrokeWidth(selected ? dp(2) : dp(1));
            } else {
                int coral = ContextCompat.getColor(this, R.color.brand_coral);
                badge.setCardBackgroundColor(theme.cardSurfaceColor);
                badge.setStrokeColor(theme.cardStrokeColor);
                icon.setImageTintList(ColorStateList.valueOf(coral));
                tvName.setTextColor(theme.textPrimaryColor);
                tvTag.setTextColor(theme.textSecondaryColor);
                cardRoot.setStrokeColor(selected ? coral : theme.cardStrokeColor);
                cardRoot.setStrokeWidth(selected ? dp(2) : dp(1));
            }

            if (selected) {
                checkCard.setVisibility(View.VISIBLE);
                checkCard.setCardBackgroundColor(theme.accentColor);
                if (ivCheck != null) {
                    ivCheck.setImageTintList(ColorStateList.valueOf(theme.accentTextColor));
                }
            } else {
                checkCard.setVisibility(View.GONE);
            }

            cardRoot.setOnClickListener(v -> {
                sessionManager.setGameThemeId(theme.id);
                renderThemePreviewCard(theme);
                sheet.dismiss();
                pendingBgmPreview = true;
                Toast.makeText(this, "Đã áp dụng chủ đề toàn app: " + theme.name, Toast.LENGTH_SHORT).show();
                recreate();
            });
            container.addView(row);
        }

        sheet.show();
    }

    private void renderAvatarPicker() {
        layoutAvatarPickerRow.removeAllViews();
        boolean darkMode = sessionManager.isDarkMode();
        int coral = ContextCompat.getColor(this, R.color.brand_coral);
        int coralSoft = ContextCompat.getColor(this, R.color.brand_coral_soft);
        int subtle = ContextCompat.getColor(this, R.color.stroke_subtle);
        int size = dp(42);
        int gap = dp(8);

        // Mục đầu tiên của danh sách Avatar: Chọn ảnh từ thư viện
        boolean isCustomPhoto = AvatarHelper.isCustomPhotoKey(selectedAvatarKey);
        MaterialCardView galleryCard = new MaterialCardView(this);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(size, size);
        gLp.setMarginEnd(gap);
        galleryCard.setLayoutParams(gLp);
        galleryCard.setRadius(size / 2f);
        galleryCard.setCardElevation(0f);
        galleryCard.setStrokeWidth(isCustomPhoto ? dp(2) : dp(1));
        galleryCard.setStrokeColor(coral);
        galleryCard.setCardBackgroundColor(coralSoft);
        galleryCard.setContentDescription("Chọn ảnh từ thư viện");

        ImageView ivGallery = new ImageView(this);
        ivGallery.setImageResource(R.drawable.ic_gallery);
        ivGallery.setImageTintList(ColorStateList.valueOf(coral));
        ivGallery.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int gPad = dp(10);
        ivGallery.setPadding(gPad, gPad, gPad, gPad);
        galleryCard.addView(ivGallery, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        galleryCard.setOnClickListener(v -> pickAvatarPhotoLauncher.launch("image/*"));
        layoutAvatarPickerRow.addView(galleryCard);

        for (AvatarHelper.AnimalPreset preset : AvatarHelper.getAllPresets()) {
            boolean selected = preset.toAvatarKey().equals(selectedAvatarKey);
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(gap);
            card.setLayoutParams(lp);
            card.setRadius(size / 2f);
            card.setCardElevation(0f);
            card.setStrokeWidth(selected ? dp(2) : dp(1));
            card.setStrokeColor(selected ? coral : subtle);
            card.setCardBackgroundColor(darkMode ? preset.bgColorDark : preset.bgColorLight);

            TextView tv = new TextView(this);
            tv.setText(preset.emoji);
            tv.setTextSize(20f);
            tv.setGravity(Gravity.CENTER);
            card.addView(tv, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

            card.setOnClickListener(v -> {
                selectedAvatarKey = preset.toAvatarKey();
                AvatarHelper.bindAvatar(tvAvatarInitial, ivAvatarPhoto, cardHeroAvatar,
                        selectedAvatarKey, SocialAuthHelper.resolvePlayerUid(this), sessionManager.isDarkMode());
                renderAvatarPicker();
                UserProfile cur = sessionManager.getCurrentUser();
                String curName = SocialAuthHelper.resolveDisplayName(this);
                String curPhone = cur != null && cur.getPhoneNumber() != null ? cur.getPhoneNumber() : "";
                SocialAuthHelper.updateUserProfile(this, curName, curPhone, selectedAvatarKey,
                        new SocialAuthHelper.AuthResultCallback() {
                            @Override public void onSuccess(UserProfile profile) {}
                            @Override public void onError(String message) {}
                        });
            });
            layoutAvatarPickerRow.addView(card);
        }
    }

    private void showEditUsernameDialog() {
        showSingleFieldDialog(
                "Tên tài khoản",
                sessionManager.getUsername(),
                "Ví dụ: quanghuy_uit",
                InputType.TYPE_CLASS_TEXT,
                value -> {
                    if (value.isEmpty()) {
                        Toast.makeText(this, "Tên tài khoản không được để trống.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sessionManager.setUsername(value);
                    tvRowUsernameValue.setText(sessionManager.getUsername());
                    Toast.makeText(this, "Đã cập nhật tên tài khoản.", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void showEditDisplayNameDialog() {
        UserProfile cur = sessionManager.getCurrentUser();
        String curPhone = cur != null && cur.getPhoneNumber() != null ? cur.getPhoneNumber() : "";
        showSingleFieldDialog(
                "Đổi tên hiển thị",
                SocialAuthHelper.resolveDisplayName(this),
                "Nhập tên hiển thị...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME,
                value -> SocialAuthHelper.updateUserProfile(this, value, curPhone, selectedAvatarKey,
                        new SocialAuthHelper.AuthResultCallback() {
                            @Override
                            public void onSuccess(UserProfile profile) {
                                if (isFinishing() || isDestroyed()) return;
                                renderAccountState();
                                Toast.makeText(ProfileActivity.this, "Đã cập nhật tên hiển thị.", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                if (!isFinishing()) Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        })
        );
    }

    private void showEditClassDialog() {
        showSingleFieldDialog(
                "Lớp học",
                sessionManager.getClassName(),
                "Ví dụ: NT118.Q21",
                InputType.TYPE_CLASS_TEXT,
                value -> {
                    sessionManager.setClassName(value);
                    tvRowClassValue.setText(value.isEmpty() ? "Chưa cập nhật" : value);
                    Toast.makeText(this, "Đã cập nhật lớp học.", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void showEditPhoneDialog() {
        UserProfile cur = sessionManager.getCurrentUser();
        String curPhone = cur != null && cur.getPhoneNumber() != null ? cur.getPhoneNumber() : "";
        String curName = SocialAuthHelper.resolveDisplayName(this);
        showSingleFieldDialog(
                "Số điện thoại",
                curPhone,
                "Ví dụ: 0912345678",
                InputType.TYPE_CLASS_PHONE,
                value -> SocialAuthHelper.updateUserProfile(this, curName, value, selectedAvatarKey,
                        new SocialAuthHelper.AuthResultCallback() {
                            @Override
                            public void onSuccess(UserProfile profile) {
                                if (isFinishing() || isDestroyed()) return;
                                renderAccountState();
                                Toast.makeText(ProfileActivity.this, "Đã cập nhật số điện thoại.", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                if (!isFinishing()) Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        })
        );
    }

    private void showLanguagePickerDialog() {
        final String[] languages = {"Tiếng Việt", "English"};
        int checked = "English".equalsIgnoreCase(sessionManager.getLanguage()) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle("Ngôn ngữ")
                .setSingleChoiceItems(languages, checked, (dialog, which) -> {
                    sessionManager.setLanguage(languages[which]);
                    tvRowLanguageValue.setText(languages[which]);
                    dialog.dismiss();
                    Toast.makeText(this, "Đã chọn ngôn ngữ: " + languages[which], Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private interface OnFieldSubmit {
        void onSubmit(String value);
    }

    private void showSingleFieldDialog(String title, String initialValue, String hint, int inputType, OnFieldSubmit onSubmit) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(12), dp(20), dp(4));

        EditText edt = new EditText(this);
        edt.setText(initialValue != null ? initialValue : "");
        edt.setHint(hint);
        edt.setInputType(inputType);
        edt.setBackgroundResource(R.drawable.bg_pill_input);
        edt.setPadding(dp(14), dp(12), dp(14), dp(12));
        edt.setTextSize(14f);
        edt.setSelection(edt.getText().length());
        container.addView(edt);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(container)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", (d, w) -> onSubmit.onSubmit(edt.getText().toString().trim()))
                .show();
    }

    private void loadRemoteStats() {
        String uid = SocialAuthHelper.resolvePlayerUid(this);
        FirebaseRepository.getInstance().fetchUserAccountState(this, uid,
                new FirebaseRepository.DataCallback<FirebaseRepository.UserAccountState>() {
                    @Override
                    public void onSuccess(FirebaseRepository.UserAccountState state) {
                        if (isFinishing() || isDestroyed() || state == null) return;
                        tvStatXp.setText(NumberFormat.getIntegerInstance(Locale.US).format(state.totalScore));
                    }

                    @Override
                    public void onError(String message) {}
                });

        FirebaseRepository.getInstance().fetchUserAttempts(this, uid,
                new FirebaseRepository.DataCallback<List<QuizAttempt>>() {
                    @Override
                    public void onSuccess(List<QuizAttempt> attempts) {
                        if (isFinishing() || isDestroyed() || attempts == null) return;
                        tvStatMatches.setText(String.valueOf(attempts.size()));
                    }

                    @Override
                    public void onError(String message) {}
                });
    }

    private void showChangePasswordDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        container.setPadding(pad, dp(10), pad, dp(4));

        EditText edtCurrent = createPasswordInput("Mật khẩu hiện tại");
        EditText edtNew = createPasswordInput("Mật khẩu mới (tối thiểu 6 ký tự)");
        EditText edtConfirm = createPasswordInput("Nhập lại mật khẩu mới");

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        container.addView(edtCurrent, lp);
        container.addView(edtNew, lp);
        container.addView(edtConfirm);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Đổi mật khẩu")
                .setView(container)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Cập nhật", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String cur = edtCurrent.getText().toString();
            String next = edtNew.getText().toString();
            String confirm = edtConfirm.getText().toString();

            if (cur.isEmpty()) {
                edtCurrent.setError("Vui lòng nhập mật khẩu hiện tại");
                return;
            }
            if (next.length() < 6) {
                edtNew.setError("Mật khẩu mới phải từ 6 ký tự");
                return;
            }
            if (!next.equals(confirm)) {
                edtConfirm.setError("Mật khẩu nhập lại không khớp");
                return;
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            SocialAuthHelper.changePassword(this, cur, next, new SocialAuthHelper.SimpleCallback() {
                @Override
                public void onSuccess(String message) {
                    if (isFinishing() || isDestroyed()) return;
                    dialog.dismiss();
                    Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }

                @Override
                public void onError(String message) {
                    if (isFinishing() || isDestroyed()) return;
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }
            });
        }));
        dialog.show();
    }

    private EditText createPasswordInput(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setBackgroundResource(R.drawable.bg_pill_input);
        edit.setPadding(dp(14), dp(12), dp(14), dp(12));
        edit.setTextSize(13.5f);
        return edit;
    }

    private void showEditServerUrlDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        container.setPadding(pad, dp(10), pad, dp(4));

        EditText edtUrl = new EditText(this);
        edtUrl.setText(sessionManager.getServerUrl());
        edtUrl.setHint(SessionManager.DEFAULT_SERVER_URL);
        edtUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        edtUrl.setBackgroundResource(R.drawable.bg_pill_input);
        edtUrl.setPadding(dp(14), dp(12), dp(14), dp(12));
        edtUrl.setTextSize(13f);
        container.addView(edtUrl);

        new AlertDialog.Builder(this)
                .setTitle("Địa chỉ Máy chủ Backend")
                .setMessage("Mặc định dùng Render Cloud (" + SessionManager.DEFAULT_SERVER_URL + ").")
                .setView(container)
                .setNeutralButton("Mặc định Cloud", (d, w) -> applyServerUrl(SessionManager.DEFAULT_SERVER_URL))
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", (d, w) -> applyServerUrl(edtUrl.getText().toString().trim()))
                .show();
    }

    private void applyServerUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        sessionManager.setServerUrl(url);
        ApiClient.resetClient();
        ArenaSocketManager.getInstance().disconnect();
        tvServerUrl.setText(sessionManager.getServerUrl());
        Toast.makeText(this, "Đã cập nhật máy chủ: " + sessionManager.getServerUrl(), Toast.LENGTH_SHORT).show();
    }

    private void confirmClearOfflineCache() {
        String uid = SocialAuthHelper.resolvePlayerUid(this);
        new AlertDialog.Builder(this)
                .setTitle("Dọn bộ nhớ Offline?")
                .setMessage("Xóa toàn bộ bộ đề đang lưu trong SQLite trên thiết bị này (bộ đề trên Cloud không bị ảnh hưởng).")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Dọn ngay", (d, w) -> {
                    offlineDbHelper.clearOfflineQuizzes(uid);
                    renderAccountState();
                    Toast.makeText(this, "Đã dọn sạch bộ nhớ đệm Offline.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Đăng xuất tài khoản")
                .setMessage("Bạn có chắc muốn đăng xuất khỏi Quiz Arena không?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (d, w) -> {
                    SocialAuthHelper.signOut(this);
                    openLoginScreen(true);
                })
                .show();
    }

    private void confirmDeleteAccount() {
        new AlertDialog.Builder(this)
                .setTitle("Xóa tài khoản vĩnh viễn?")
                .setMessage("Hành động này sẽ xóa tài khoản Firebase và hồ sơ của bạn vĩnh viễn, không thể khôi phục.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa vĩnh viễn", (d, w) -> SocialAuthHelper.deleteCurrentAccount(
                        this,
                        new SocialAuthHelper.SimpleCallback() {
                            @Override
                            public void onSuccess(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                                openLoginScreen(true);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    private void openLoginScreen(boolean skipOnboarding) {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.putExtra(LoginActivity.EXTRA_SKIP_ONBOARDING, skipOnboarding);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private String resolveProviderLabel(String provider) {
        if ("google".equals(provider)) return "Google";
        if ("facebook".equals(provider)) return "Facebook";
        if ("phone".equals(provider)) return "Số điện thoại";
        if ("email".equals(provider)) return "Email";
        if ("guest".equals(provider)) return "Chế độ Khách";
        return "Tài khoản";
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
