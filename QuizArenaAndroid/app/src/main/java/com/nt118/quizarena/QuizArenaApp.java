package com.nt118.quizarena;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;
import com.nt118.quizarena.utils.SessionManager;

public class QuizArenaApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Áp dụng chế độ giao diện Sáng / Tối đã lưu trong SharedPreferences
        SessionManager sessionManager = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(
                sessionManager.isDarkMode()
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO
        );
    }
}
