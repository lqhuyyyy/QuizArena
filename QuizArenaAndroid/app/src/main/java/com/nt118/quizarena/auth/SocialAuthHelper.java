package com.nt118.quizarena.auth;

import android.content.Context;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FacebookAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.UserProfile;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Nguyễn Thái Hùng): Xác thực Email, Google & Facebook qua Firebase
 * Nhánh làm việc: feat/member2-auth-realtime-arena
 * ============================================================================
 *
 * TODO [Nguyễn Thái Hùng]:
 * 1. Trong LoginActivity, dùng GoogleSignInClient (với R.string.google_web_client_id) lấy idToken
 *    rồi gọi signInWithGoogleIdToken(...) bên dưới.
 * 2. Khởi tạo FacebookSdk + CallbackManager + LoginManager lấy AccessToken.getToken()
 *    rồi gọi signInWithFacebookToken(...) bên dưới.
 */
public class SocialAuthHelper {

    public interface AuthResultCallback {
        void onSuccess(UserProfile profile);
        void onError(String message);
    }

    public static void signInWithEmail(Context context, String email, String password, AuthResultCallback callback) {
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            UserProfile mock = new UserProfile("mock_" + email.hashCode(), email, email.split("@")[0], "email_fallback", 0);
            callback.onSuccess(mock);
            return;
        }
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> handleFirebaseUser(context, result.getUser(), "email", callback))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public static void registerWithEmail(Context context, String email, String password, String displayName, AuthResultCallback callback) {
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            UserProfile mock = new UserProfile("mock_" + email.hashCode(), email, displayName, "email_fallback", 0);
            callback.onSuccess(mock);
            return;
        }
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    UserProfile profile = new UserProfile(
                            result.getUser().getUid(),
                            email,
                            displayName,
                            "email",
                            0
                    );
                    FirebaseRepository.getInstance().saveUserProfile(context, profile, null);
                    callback.onSuccess(profile);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public static void signInWithGoogleIdToken(Context context, String idToken, AuthResultCallback callback) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener(result -> handleFirebaseUser(context, result.getUser(), "google", callback))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public static void signInWithFacebookToken(Context context, String accessToken, AuthResultCallback callback) {
        AuthCredential credential = FacebookAuthProvider.getCredential(accessToken);
        FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener(result -> handleFirebaseUser(context, result.getUser(), "facebook", callback))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    private static void handleFirebaseUser(Context context, FirebaseUser fbUser, String provider, AuthResultCallback callback) {
        if (fbUser == null) {
            callback.onError("Không lấy được thông tin người dùng từ Firebase.");
            return;
        }
        String name = fbUser.getDisplayName() != null && !fbUser.getDisplayName().isEmpty()
                ? fbUser.getDisplayName()
                : (fbUser.getEmail() != null ? fbUser.getEmail().split("@")[0] : "Người chơi");

        UserProfile profile = new UserProfile(fbUser.getUid(), fbUser.getEmail(), name, provider, 0);
        if (fbUser.getPhotoUrl() != null) {
            profile.setAvatarUrl(fbUser.getPhotoUrl().toString());
        }
        FirebaseRepository.getInstance().saveUserProfile(context, profile, null);
        callback.onSuccess(profile);
    }
}
