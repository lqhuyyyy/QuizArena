package com.nt118.quizarena.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.nt118.quizarena.model.UserProfile;

import java.util.Locale;

/**
 * Tầng Core Dùng Chung (SharedPreferences):
 * Quản lý phiên đăng nhập, hồ sơ mở rộng (username, lớp, ngôn ngữ),
 * cài đặt trò chơi (đọc to, nhạc nền, SFX, meme, chủ đề) và Dark Mode / Backend URL.
 */
public class SessionManager {
    private static final String PREF_NAME = "quizarena_session_prefs";
    private static final String KEY_UID = "user_uid";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_PHONE = "user_phone";
    private static final String KEY_DISPLAY_NAME = "user_display_name";
    private static final String KEY_USERNAME = "user_handle";
    private static final String KEY_CLASS_NAME = "user_class_name";
    private static final String KEY_LANGUAGE = "app_language";
    private static final String KEY_AVATAR = "user_avatar";
    private static final String KEY_PROVIDER = "auth_provider";
    private static final String KEY_KEEP_SIGNED_IN = "keep_signed_in";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_SERVER_URL = "server_url";

    // Cài đặt trò chơi (tham khảo chuẩn Quizizz Settings)
    private static final String KEY_READ_ALOUD = "game_read_aloud";
    private static final String KEY_BG_MUSIC = "game_bg_music";
    private static final String KEY_SFX = "game_sfx";
    private static final String KEY_MEME = "game_meme";
    private static final String KEY_GAME_THEME = "game_theme_id";

    // Mặc định trỏ thẳng về Backend Cloud trên Render (ai cài APK cũng dùng chung 24/7)
    public static final String DEFAULT_SERVER_URL = "https://quizarena-8o22.onrender.com/";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveUser(UserProfile user) {
        if (user == null) return;
        prefs.edit()
                .putString(KEY_UID, user.getUid())
                .putString(KEY_EMAIL, user.getEmail())
                .putString(KEY_PHONE, user.getPhoneNumber())
                .putString(KEY_DISPLAY_NAME, user.getDisplayName())
                .putString(KEY_AVATAR, user.getAvatarUrl())
                .putString(KEY_PROVIDER, user.getAuthProvider())
                .apply();
    }

    public UserProfile getCurrentUser() {
        String uid = prefs.getString(KEY_UID, null);
        if (uid == null || uid.trim().isEmpty()) {
            return null;
        }
        UserProfile profile = new UserProfile(
                uid,
                prefs.getString(KEY_EMAIL, ""),
                prefs.getString(KEY_DISPLAY_NAME, "Sinh viên UIT"),
                prefs.getString(KEY_PROVIDER, "dev_mock"),
                0
        );
        String phone = prefs.getString(KEY_PHONE, null);
        if (phone != null && !phone.trim().isEmpty()) {
            profile.setPhoneNumber(phone);
        }
        String avatar = prefs.getString(KEY_AVATAR, null);
        if (avatar != null && !avatar.trim().isEmpty()) {
            profile.setAvatarUrl(avatar);
        }
        return profile;
    }

    public boolean isLoggedIn() {
        return getCurrentUser() != null;
    }

    public void setKeepSignedIn(boolean keepSignedIn) {
        prefs.edit().putBoolean(KEY_KEEP_SIGNED_IN, keepSignedIn).apply();
    }

    public boolean isKeepSignedIn() {
        return prefs.getBoolean(KEY_KEEP_SIGNED_IN, true);
    }

    public void logout() {
        prefs.edit()
                .remove(KEY_UID)
                .remove(KEY_EMAIL)
                .remove(KEY_PHONE)
                .remove(KEY_DISPLAY_NAME)
                .remove(KEY_USERNAME)
                .remove(KEY_CLASS_NAME)
                .remove(KEY_AVATAR)
                .remove(KEY_PROVIDER)
                .remove(KEY_KEEP_SIGNED_IN)
                .apply();
    }

    public String getUsername() {
        String saved = prefs.getString(KEY_USERNAME, null);
        if (saved != null && !saved.trim().isEmpty()) {
            return saved.trim();
        }
        UserProfile user = getCurrentUser();
        return buildDefaultHandle(
                user != null ? user.getDisplayName() : null,
                user != null ? user.getUid() : null
        );
    }

    public void setUsername(String username) {
        if (username == null) return;
        String clean = username.trim().replaceAll("\\s+", "_");
        prefs.edit().putString(KEY_USERNAME, clean).apply();
    }

    public String getClassName() {
        return prefs.getString(KEY_CLASS_NAME, "");
    }

    public void setClassName(String className) {
        prefs.edit().putString(KEY_CLASS_NAME, className == null ? "" : className.trim()).apply();
    }

    public String getLanguage() {
        return prefs.getString(KEY_LANGUAGE, "Tiếng Việt");
    }

    public void setLanguage(String language) {
        if (language == null || language.trim().isEmpty()) return;
        prefs.edit().putString(KEY_LANGUAGE, language.trim()).apply();
    }

    public boolean isReadAloudEnabled() {
        return prefs.getBoolean(KEY_READ_ALOUD, false);
    }

    public void setReadAloudEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_READ_ALOUD, enabled).apply();
    }

    public boolean isBgMusicEnabled() {
        return prefs.getBoolean(KEY_BG_MUSIC, true);
    }

    public void setBgMusicEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BG_MUSIC, enabled).apply();
    }

    public boolean isSfxEnabled() {
        return prefs.getBoolean(KEY_SFX, true);
    }

    public void setSfxEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SFX, enabled).apply();
    }

    public boolean isMemeEnabled() {
        return prefs.getBoolean(KEY_MEME, true);
    }

    public void setMemeEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_MEME, enabled).apply();
    }

    public String getGameThemeId() {
        return QuizThemeCatalog.resolve(prefs.getString(KEY_GAME_THEME, QuizThemeCatalog.THEME_DEFAULT)).id;
    }

    public void setGameThemeId(String themeId) {
        String safeId = QuizThemeCatalog.resolve(themeId).id;
        prefs.edit().putString(KEY_GAME_THEME, safeId).apply();
    }

    public boolean isDarkMode() {
        return prefs.getBoolean(KEY_DARK_MODE, false);
    }

    public void setDarkMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply();
    }

    public String getServerUrl() {
        return prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL);
    }

    public void setServerUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        String formatted = url.trim();
        if (!formatted.startsWith("http://") && !formatted.startsWith("https://")) {
            formatted = "http://" + formatted;
        }
        if (!formatted.endsWith("/")) {
            formatted = formatted + "/";
        }
        prefs.edit().putString(KEY_SERVER_URL, formatted).apply();
    }

    public static String buildDefaultHandle(String displayName, String uid) {
        String base = displayName == null ? "quizplayer" : displayName.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
        if (base.isEmpty()) base = "quizplayer";
        if (base.length() > 14) base = base.substring(0, 14);
        String suffix = uid != null && uid.length() >= 4
                ? String.valueOf(Math.abs(uid.hashCode() % 90000) + 10000)
                : "11800";
        return base + "_" + suffix;
    }
}
