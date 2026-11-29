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
 * PHÂN HỆ THÀNH VIÊN 2 (Nguyễn Thái Hùng): Màn hình Đăng nhập (Email / Google / Facebook)
 * Nhánh làm việc: feat/member2-auth-realtime-arena
 * ============================================================================
 *
 * TODO [Nguyễn Thái Hùng]:
 * 1. Tích hợp ActivityResultLauncher cho GoogleSignIn.getClient(...) -> lấy account.getIdToken()
 *    truyền vào SocialAuthHelper.signInWithGoogleIdToken(...).
 * 2. Tích hợp Facebook LoginManager.getInstance().logInWithReadPermissions(...) -> truyền token
 *    vào SocialAuthHelper.signInWithFacebookToken(...).
 * 3. Nâng cấp giao diện sang TextInputLayout (có nút ẩn/hiện mật khẩu & ProgressBar khi đang gọi mạng).
 */
public class LoginActivity extends AppCompatActivity {

    private EditText edtEmail;
    private EditText edtPassword;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        sessionManager = new SessionManager(this);
        edtEmail = findViewById(R.id.edtLoginEmail);
        edtPassword = findViewById(R.id.edtLoginPassword);

        findViewById(R.id.btnLoginSubmit).setOnClickListener(v -> attemptEmailLogin());

        findViewById(R.id.btnGoogleSignIn).setOnClickListener(v ->
                Toast.makeText(this, "TODO [TV2]: Gắn GoogleSignInClient theo docs/FIREBASE_GOOGLE_FACEBOOK_SETUP.md", Toast.LENGTH_LONG).show());

        findViewById(R.id.btnFacebookSignIn).setOnClickListener(v ->
                Toast.makeText(this, "TODO [TV2]: Gắn Facebook LoginManager theo docs/FIREBASE_GOOGLE_FACEBOOK_SETUP.md", Toast.LENGTH_LONG).show());

        findViewById(R.id.btnGoRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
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

        SocialAuthHelper.signInWithEmail(this, email, password, new SocialAuthHelper.AuthResultCallback() {
            @Override
            public void onSuccess(UserProfile profile) {
                sessionManager.saveUser(profile);
                startActivity(new Intent(LoginActivity.this, MainActivity.class));
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(LoginActivity.this, "Đăng nhập thất bại: " + message, Toast.LENGTH_LONG).show();
            }
        });
    }
}
