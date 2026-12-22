package com.nt118.quizarena.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Nguyễn Thái Hùng): Màn hình Đăng ký Tài khoản
 * ============================================================================
 */
public class RegisterActivity extends AppCompatActivity {

    private ProgressBar progressBar;
    private MaterialButton btnRegisterSubmit;
    private MaterialButton btnBackToLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        EditText edtName = findViewById(R.id.edtRegName);
        EditText edtEmail = findViewById(R.id.edtRegEmail);
        EditText edtPassword = findViewById(R.id.edtRegPassword);
        progressBar = findViewById(R.id.regProgressBar);
        btnRegisterSubmit = findViewById(R.id.btnRegisterSubmit);
        btnBackToLogin = findViewById(R.id.btnBackToLogin);

        btnBackToLogin.setOnClickListener(v -> finish());

        btnRegisterSubmit.setOnClickListener(v -> {
            String name = edtName.getText().toString().trim();
            String email = edtEmail.getText().toString().trim();
            String password = edtPassword.getText().toString();

            if (name.isEmpty()) {
                edtName.setError("Vui lòng nhập tên hiển thị");
                return;
            }
            if (!QuizValidator.isValidEmailOrPhone(email)) {
                edtEmail.setError("Email hoặc số điện thoại không hợp lệ");
                return;
            }
            if (password.length() < 6) {
                edtPassword.setError("Mật khẩu phải từ 6 ký tự");
                return;
            }

            setLoading(true);
            SocialAuthHelper.registerWithEmailOrPhone(this, email, password, name, new SocialAuthHelper.AuthResultCallback() {
                @Override
                public void onSuccess(UserProfile profile) {
                    if (isFinishing() || isDestroyed()) return;
                    SessionManager sessionManager = new SessionManager(RegisterActivity.this);
                    sessionManager.setKeepSignedIn(true);
                    sessionManager.saveUser(profile);
                    Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                }

                @Override
                public void onError(String message) {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    Toast.makeText(RegisterActivity.this, "Lỗi đăng ký: " + message, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void setLoading(boolean loading) {
        if (progressBar != null) {
            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (btnRegisterSubmit != null) btnRegisterSubmit.setEnabled(!loading);
        if (btnBackToLogin != null) btnBackToLogin.setEnabled(!loading);
    }
}
