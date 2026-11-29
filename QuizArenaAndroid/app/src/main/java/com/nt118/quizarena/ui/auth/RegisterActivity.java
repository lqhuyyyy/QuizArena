package com.nt118.quizarena.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        EditText edtName = findViewById(R.id.edtRegName);
        EditText edtEmail = findViewById(R.id.edtRegEmail);
        EditText edtPassword = findViewById(R.id.edtRegPassword);

        findViewById(R.id.btnRegisterSubmit).setOnClickListener(v -> {
            String name = edtName.getText().toString().trim();
            String email = edtEmail.getText().toString().trim();
            String password = edtPassword.getText().toString();

            if (name.isEmpty()) {
                edtName.setError("Vui lòng nhập tên hiển thị");
                return;
            }
            if (!QuizValidator.isValidEmail(email)) {
                edtEmail.setError("Email không hợp lệ");
                return;
            }
            if (password.length() < 6) {
                edtPassword.setError("Mật khẩu phải từ 6 ký tự");
                return;
            }

            SocialAuthHelper.registerWithEmail(this, email, password, name, new SocialAuthHelper.AuthResultCallback() {
                @Override
                public void onSuccess(UserProfile profile) {
                    new SessionManager(RegisterActivity.this).saveUser(profile);
                    startActivity(new Intent(RegisterActivity.this, MainActivity.class));
                    finish();
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(RegisterActivity.this, "Lỗi đăng ký: " + message, Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
