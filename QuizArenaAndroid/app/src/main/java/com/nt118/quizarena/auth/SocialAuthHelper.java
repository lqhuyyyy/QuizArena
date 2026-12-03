package com.nt118.quizarena.auth;

import android.content.Context;
import android.util.Log;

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
 * Social providers first authenticate through Firebase, then persist the shared user profile.
 */
public class SocialAuthHelper {
    private static final String TAG = "SocialAuthHelper";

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
                .addOnFailureListener(e -> callback.onError(messageOrFallback(e)));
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
                    saveProfile(context, profile, callback);
                })
                .addOnFailureListener(e -> callback.onError(messageOrFallback(e)));
    }

    public static void signInWithGoogleIdToken(Context context, String idToken, AuthResultCallback callback) {
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            callback.onError("Firebase chưa được cấu hình cho ứng dụng này.");
            return;
        }
        if (idToken == null || idToken.trim().isEmpty()) {
            callback.onError("Google không trả về ID token hợp lệ.");
            return;
        }

        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener(result -> handleFirebaseUser(context, result.getUser(), "google", callback))
                .addOnFailureListener(e -> callback.onError(messageOrFallback(e)));
    }

    public static void signInWithFacebookToken(Context context, String accessToken, AuthResultCallback callback) {
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            callback.onError("Firebase chưa được cấu hình cho ứng dụng này.");
            return;
        }
        if (accessToken == null || accessToken.trim().isEmpty()) {
            callback.onError("Facebook không trả về access token hợp lệ.");
            return;
        }

        AuthCredential credential = FacebookAuthProvider.getCredential(accessToken);
        FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener(result -> handleFirebaseUser(context, result.getUser(), "facebook", callback))
                .addOnFailureListener(e -> callback.onError(messageOrFallback(e)));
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
        saveProfile(context, profile, callback);
    }

    private static void saveProfile(Context context, UserProfile profile, AuthResultCallback callback) {
        // Persist in the background. Firestore queues writes while offline, so its completion callback
        // must not hold the user on the login screen after Firebase Authentication has succeeded.
        try {
            FirebaseRepository.getInstance().saveUserProfile(context, profile,
                    new FirebaseRepository.DataCallback<UserProfile>() {
                        @Override
                        public void onSuccess(UserProfile savedProfile) {
                            Log.d(TAG, "User profile saved to Firestore.");
                        }

                        @Override
                        public void onError(String message) {
                            Log.w(TAG, "Could not save user profile to Firestore: " + message);
                        }
                    });
        } catch (Exception error) {
            Log.w(TAG, "Could not start saving user profile to Firestore.", error);
        }

        // Auth succeeded. Let LoginActivity save the local session and continue immediately.
        callback.onSuccess(profile);
    }

    private static String messageOrFallback(Exception error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Có lỗi khi kết nối dịch vụ xác thực."
                : message;
    }
}
