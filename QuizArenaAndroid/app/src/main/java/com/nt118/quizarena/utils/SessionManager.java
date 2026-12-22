package com.nt118.quizarena.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.nt118.quizarena.model.UserProfile;

/**
 * Tầng Core Dùng Chung (Áp dụng kiến thức Lab 4 - SharedPreferences):
 * Quản lý phiên người dùng đang đăng nhập, chế độ Dark Mode và địa chỉ Backend Server.
 */
public class SessionManager {
    private static final String PREF_NAME = "quizarena_session_prefs";
    private static final String KEY_UID = "user_uid";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_PHONE = "user_phone";
    private static final String KEY_DISPLAY_NAME = "user_display_name";
    private static final String KEY_PROVIDER = "auth_provider";
    private static final String KEY_KEEP_SIGNED_IN = "keep_signed_in";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_SERVER_URL = "server_url";

    // Mặc định trỏ thẳng về Backend Cloud trên Render (ai cài APK cũng dùng chung 24/7, không cần bật backend cục bộ)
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
                .remove(KEY_PROVIDER)
                .remove(KEY_KEEP_SIGNED_IN)
                .apply();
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
}
