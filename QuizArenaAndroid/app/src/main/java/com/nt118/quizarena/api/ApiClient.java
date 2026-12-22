package com.nt118.quizarena.api;

import android.content.Context;
import com.nt118.quizarena.utils.SessionManager;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Tầng Core Dùng Chung: Khởi tạo Retrofit 2.
 * Mặc định gọi http://127.0.0.1:3000/ (nhờ adb reverse trong Start-QuizArena-Dev.bat),
 * đồng thời cho phép đổi sang IP LAN bất kỳ lúc nào qua SessionManager.
 */
public class ApiClient {
    private static String currentBaseUrl = null;
    private static Retrofit retrofit = null;

    public static synchronized ApiService getService(Context context) {
        SessionManager sessionManager = new SessionManager(context);
        String savedUrl = sessionManager.getServerUrl();

        if (retrofit == null || !savedUrl.equals(currentBaseUrl)) {
            currentBaseUrl = savedUrl;
            OkHttpClient okHttpClient = new OkHttpClient.Builder()
                    .connectTimeout(45, TimeUnit.SECONDS) // Đủ thời gian đánh thức server miễn phí (Render)
                    .readTimeout(90, TimeUnit.SECONDS)    // Đủ thời gian cho Gemini đọc file PDF dài
                    .writeTimeout(45, TimeUnit.SECONDS)
                    .build();

            retrofit = new Retrofit.Builder()
                    .baseUrl(currentBaseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return retrofit.create(ApiService.class);
    }

    public static synchronized void resetClient() {
        retrofit = null;
    }
}
