package com.nt118.quizarena.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.facebook.FacebookSdk;
import com.facebook.login.LoginManager;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FacebookAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.utils.AvatarHelper;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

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
    private static final String PREF_GUEST = "quizarena_guest_prefs";
    private static final String KEY_GUEST_UID = "guest_uid";

    public interface AuthResultCallback {
        void onSuccess(UserProfile profile);
        void onError(String message);
    }

    public static void signInWithEmail(Context context, String email, String password, AuthResultCallback callback) {
        signInWithEmailOrPhone(context, email, password, callback);
    }

    public static void signInWithEmailOrPhone(Context context, String identifier, String password, AuthResultCallback callback) {
        boolean isPhone = !QuizValidator.isValidEmail(identifier) && QuizValidator.isValidPhone(identifier);
        String authEmail = QuizValidator.toFirebaseAuthEmail(identifier);
        String normalizedPhone = isPhone ? QuizValidator.normalizePhone(identifier) : null;
        if (authEmail.isEmpty()) {
            callback.onError("Email hoặc số điện thoại không hợp lệ.");
            return;
        }
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            String display = isPhone ? normalizedPhone : authEmail.split("@")[0];
            UserProfile mock = new UserProfile(
                    "mock_" + authEmail.hashCode(),
                    isPhone ? "" : authEmail,
                    display,
                    isPhone ? "phone_fallback" : "email_fallback",
                    0
            );
            mock.setPhoneNumber(normalizedPhone);
            callback.onSuccess(mock);
            return;
        }
        FirebaseAuth.getInstance().signInWithEmailAndPassword(authEmail, password)
                .addOnSuccessListener(result -> handleFirebaseUser(
                        context, result.getUser(), isPhone ? "phone" : "email", callback))
                .addOnFailureListener(e -> callback.onError(messageOrFallback(e)));
    }

    public static void registerWithEmail(Context context, String email, String password, String displayName, AuthResultCallback callback) {
        registerWithEmailOrPhone(context, email, password, displayName, callback);
    }

    public static void registerWithEmailOrPhone(Context context, String identifier, String password, String displayName, AuthResultCallback callback) {
        boolean isPhone = !QuizValidator.isValidEmail(identifier) && QuizValidator.isValidPhone(identifier);
        String authEmail = QuizValidator.toFirebaseAuthEmail(identifier);
        String normalizedPhone = isPhone ? QuizValidator.normalizePhone(identifier) : null;
        if (authEmail.isEmpty()) {
            callback.onError("Email hoặc số điện thoại không hợp lệ.");
            return;
        }
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            UserProfile mock = new UserProfile(
                    "mock_" + authEmail.hashCode(),
                    isPhone ? "" : authEmail,
                    displayName,
                    isPhone ? "phone_fallback" : "email_fallback",
                    0
            );
            mock.setPhoneNumber(normalizedPhone);
            mock.setAvatarUrl(AvatarHelper.pickRandomAvatarKey());
            callback.onSuccess(mock);
            return;
        }
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(authEmail, password)
                .addOnSuccessListener(result -> {
                    FirebaseUser fbUser = result.getUser();
                    if (fbUser == null) {
                        callback.onError("Không tạo được tài khoản Firebase.");
                        return;
                    }
                    fbUser.updateProfile(new UserProfileChangeRequest.Builder()
                            .setDisplayName(displayName)
                            .build());
                    UserProfile profile = new UserProfile(
                            fbUser.getUid(),
                            isPhone ? "" : authEmail,
                            displayName,
                            isPhone ? "phone" : "email",
                            0
                    );
                    profile.setPhoneNumber(normalizedPhone);
                    profile.setAvatarUrl(AvatarHelper.pickRandomAvatarKey());
                    saveProfile(context, profile, true, callback);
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
                .addOnFailureListener(e -> {
                    String msg = messageOrFallback(e);
                    if (msg.contains("account-exists-with-different-credential")
                            || msg.contains("different sign-in credentials")) {
                        callback.onError("Email của tài khoản Facebook này đã được dùng cho phương thức đăng nhập khác (Email/Google). Hãy bật chế độ nhiều tài khoản cùng email trong Firebase Auth → Settings hoặc đăng nhập bằng phương thức cũ.");
                    } else {
                        callback.onError(msg);
                    }
                });
    }

    private static void handleFirebaseUser(Context context, FirebaseUser fbUser, String provider, AuthResultCallback callback) {
        if (fbUser == null) {
            callback.onError("Không lấy được thông tin người dùng từ Firebase.");
            return;
        }
        UserProfile profile = buildProfileFromFirebaseUser(fbUser, provider);
        saveProfile(context, profile, false, callback);
    }

    private static UserProfile buildProfileFromFirebaseUser(FirebaseUser fbUser, String provider) {
        String rawEmail = fbUser.getEmail();
        boolean isSyntheticPhone = QuizValidator.isSyntheticPhoneEmail(rawEmail);
        String phone = isSyntheticPhone ? QuizValidator.extractDisplayIdentifier(rawEmail) : fbUser.getPhoneNumber();
        String realEmail = isSyntheticPhone ? "" : (rawEmail != null ? rawEmail : "");
        String resolvedProvider = isSyntheticPhone ? "phone" : provider;

        String name;
        if (fbUser.getDisplayName() != null && !fbUser.getDisplayName().isEmpty()) {
            name = fbUser.getDisplayName();
        } else if (phone != null && !phone.isEmpty()) {
            name = phone;
        } else if (!realEmail.isEmpty()) {
            name = realEmail.split("@")[0];
        } else {
            name = "Người chơi";
        }

        UserProfile profile = new UserProfile(fbUser.getUid(), realEmail, name, resolvedProvider, 0);
        if (phone != null && !phone.isEmpty()) {
            profile.setPhoneNumber(phone);
        }
        profile.setAvatarUrl(AvatarHelper.pickRandomAvatarKey());
        return profile;
    }

    private static String resolveFirebaseProvider(FirebaseUser fbUser) {
        if (fbUser == null) return "email";
        if (QuizValidator.isSyntheticPhoneEmail(fbUser.getEmail())) {
            return "phone";
        }
        if (fbUser.getProviderData() != null) {
            for (UserInfo info : fbUser.getProviderData()) {
                if (info == null || info.getProviderId() == null) continue;
                if ("google.com".equals(info.getProviderId())) return "google";
                if ("facebook.com".equals(info.getProviderId())) return "facebook";
                if ("phone".equals(info.getProviderId())) return "phone";
            }
        }
        return "email";
    }

    /**
     * Xác định tài khoản có phải tài khoản đã đăng nhập thật (không phải Khách hoặc Dev Mock)
     * để được giữ phiên tự động khi mở lại ứng dụng.
     */
    public static boolean isPersistentAccount(UserProfile profile) {
        if (profile == null || profile.getUid() == null) return false;
        String uid = profile.getUid().trim();
        if (uid.isEmpty() || uid.startsWith("guest_")) return false;
        String provider = profile.getAuthProvider() == null
                ? ""
                : profile.getAuthProvider().trim().toLowerCase(Locale.US);
        return !provider.isEmpty() && !"guest".equals(provider) && !"dev_mock".equals(provider);
    }

    private static boolean isFirebaseAccount(UserProfile profile) {
        if (profile == null || profile.getAuthProvider() == null) return false;
        String provider = profile.getAuthProvider().trim().toLowerCase(Locale.US);
        return "email".equals(provider)
                || "phone".equals(provider)
                || "google".equals(provider)
                || "facebook".equals(provider);
    }

    /**
     * Khôi phục phiên đăng nhập đã lưu trên thiết bị sau khi tắt tiến trình app.
     * Trả về UserProfile nếu đã đăng nhập và được phép tự động vào Trang chủ; ngược lại trả về null.
     */
    public static UserProfile restoreSavedSession(Context context) {
        SessionManager sessionManager = new SessionManager(context);
        if (!sessionManager.isKeepSignedIn()) {
            return null;
        }

        UserProfile saved = sessionManager.getCurrentUser();
        boolean firebaseConfigured = FirebaseRepository.getInstance().isFirebaseConfigured(context);
        if (firebaseConfigured) {
            FirebaseUser fbUser = null;
            try {
                fbUser = FirebaseAuth.getInstance().getCurrentUser();
            } catch (Exception e) {
                Log.w(TAG, "Unable to read Firebase currentUser", e);
            }

            if (fbUser != null) {
                if (isPersistentAccount(saved) && fbUser.getUid().equals(saved.getUid())) {
                    return saved;
                }
                UserProfile rebuilt = buildProfileFromFirebaseUser(fbUser, resolveFirebaseProvider(fbUser));
                sessionManager.saveUser(rebuilt);
                return rebuilt;
            }

            // Firebase đã cấu hình nhưng phiên Firebase không còn tồn tại -> xóa phiên cũ tránh lệch trạng thái
            if (saved != null && isFirebaseAccount(saved)) {
                sessionManager.logout();
                return null;
            }
            return isPersistentAccount(saved) ? saved : null;
        }

        return isPersistentAccount(saved) ? saved : null;
    }

    private static void saveProfile(Context context, UserProfile profile, boolean isNewUser, AuthResultCallback callback) {
        // Persist in the background. Firestore queues writes while offline, so its completion callback
        // must not hold the user on the login screen after Firebase Authentication has succeeded.
        try {
            if (!FirebaseRepository.getInstance().isFirebaseConfigured(context) || isNewUser) {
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
            } else {
                mergeExistingUserProfile(profile);
            }
        } catch (Exception error) {
            Log.w(TAG, "Could not start saving user profile to Firestore.", error);
        }

        // Auth succeeded. Let LoginActivity save the local session and continue immediately.
        callback.onSuccess(profile);
    }

    private static void mergeExistingUserProfile(UserProfile profile) {
        DocumentReference userRef = FirebaseFirestore.getInstance()
                .collection(FirebaseRepository.COL_USERS)
                .document(profile.getUid());

        Map<String, Object> profileFields = new HashMap<>();
        profileFields.put("uid", profile.getUid());
        profileFields.put("email", profile.getEmail());
        profileFields.put("displayName", profile.getDisplayName());
        profileFields.put("authProvider", profile.getAuthProvider());
        if (profile.getPhoneNumber() != null && !profile.getPhoneNumber().isEmpty()) {
            profileFields.put("phoneNumber", profile.getPhoneNumber());
        }

        userRef.get()
                .addOnSuccessListener(snapshot -> {
                    if (!snapshot.exists()) {
                        profileFields.put("totalScore", 0);
                        String chosenAvatar = AvatarHelper.isValidStoredAvatar(profile.getAvatarUrl())
                                ? profile.getAvatarUrl()
                                : AvatarHelper.pickRandomAvatarKey();
                        profileFields.put("avatarUrl", chosenAvatar);
                        profile.setAvatarUrl(chosenAvatar);
                    } else {
                        String existingAvatar = snapshot.getString("avatarUrl");
                        if (!AvatarHelper.isValidStoredAvatar(existingAvatar)) {
                            String chosenAvatar = AvatarHelper.pickRandomAvatarKey();
                            profileFields.put("avatarUrl", chosenAvatar);
                            profile.setAvatarUrl(chosenAvatar);
                        } else {
                            profile.setAvatarUrl(existingAvatar);
                        }
                    }
                    userRef.set(profileFields, SetOptions.merge())
                            .addOnFailureListener(e -> Log.w(TAG, "Merge user profile failed: " + e.getMessage()));
                })
                .addOnFailureListener(e -> userRef.set(profileFields, SetOptions.merge())
                        .addOnFailureListener(err -> Log.w(TAG, "Offline merge user profile failed: " + err.getMessage())));
    }

    /** Cộng dồn điểm sau trận đấu mà không ghi đè các trường hồ sơ khác trên Firestore. */
    public static void incrementUserTotalScore(Context context, String userUid, int deltaScore) {
        if (deltaScore <= 0 || userUid == null || userUid.trim().isEmpty()) return;
        if (userUid.startsWith("mock_") || userUid.startsWith("guest_")) return;
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) return;

        Map<String, Object> updates = new HashMap<>();
        updates.put("uid", userUid);
        updates.put("totalScore", FieldValue.increment(deltaScore));

        FirebaseFirestore.getInstance()
                .collection(FirebaseRepository.COL_USERS)
                .document(userUid)
                .set(updates, SetOptions.merge())
                .addOnFailureListener(e -> Log.w(TAG, "Could not increment totalScore: " + e.getMessage()));
    }

    /** Lấy UID duy nhất cho người chơi hiện tại, tạo UUID riêng cho mỗi thiết bị khách để tránh trùng guest_uid. */
    public static String resolvePlayerUid(Context context) {
        UserProfile user = new SessionManager(context).getCurrentUser();
        if (user != null && user.getUid() != null && !user.getUid().trim().isEmpty()) {
            return user.getUid().trim();
        }
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREF_GUEST, Context.MODE_PRIVATE);
        String guestUid = prefs.getString(KEY_GUEST_UID, null);
        if (guestUid == null || guestUid.trim().isEmpty()) {
            guestUid = "guest_" + UUID.randomUUID().toString().substring(0, 8);
            prefs.edit().putString(KEY_GUEST_UID, guestUid).apply();
        }
        return guestUid;
    }

    public static String resolveDisplayName(Context context) {
        UserProfile user = new SessionManager(context).getCurrentUser();
        if (user != null && user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()) {
            return user.getDisplayName().trim();
        }
        return "Khách LDPlayer";
    }

    public interface SimpleCallback {
        void onSuccess(String message);
        void onError(String message);
    }

    /**
     * Cập nhật Tên hiển thị, Số điện thoại & Avatar con vật đồng bộ lên Firebase Auth, Cloud Firestore và SessionManager.
     */
    public static void updateUserProfile(Context context, String newDisplayName, String newPhone, AuthResultCallback callback) {
        updateUserProfile(context, newDisplayName, newPhone, null, callback);
    }

    public static void updateUserProfile(Context context, String newDisplayName, String newPhone,
                                         String newAvatarKey, AuthResultCallback callback) {
        SessionManager sessionManager = new SessionManager(context);
        UserProfile current = sessionManager.getCurrentUser();
        if (current == null) {
            if (callback != null) callback.onError("Chưa có phiên tài khoản để cập nhật.");
            return;
        }

        String trimmedName = newDisplayName == null ? "" : newDisplayName.trim();
        if (trimmedName.length() < 2) {
            if (callback != null) callback.onError("Tên hiển thị phải có ít nhất 2 ký tự.");
            return;
        }
        String trimmedPhone = newPhone == null ? "" : newPhone.trim();
        if (!trimmedPhone.isEmpty() && !QuizValidator.isValidPhone(trimmedPhone)) {
            if (callback != null) callback.onError("Số điện thoại không hợp lệ.");
            return;
        }
        String normalizedPhone = trimmedPhone.isEmpty() ? "" : QuizValidator.normalizePhone(trimmedPhone);

        current.setDisplayName(trimmedName);
        current.setPhoneNumber(normalizedPhone);
        if (AvatarHelper.isValidStoredAvatar(newAvatarKey)) {
            current.setAvatarUrl(newAvatarKey);
        }
        sessionManager.saveUser(current);

        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)
                || current.getUid() == null
                || current.getUid().startsWith("guest_")
                || current.getUid().startsWith("mock_")) {
            if (callback != null) callback.onSuccess(current);
            return;
        }

        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        if (fbUser != null) {
            fbUser.updateProfile(new UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmedName)
                    .build());
        }

        Map<String, Object> patch = new HashMap<>();
        patch.put("uid", current.getUid());
        patch.put("displayName", trimmedName);
        patch.put("phoneNumber", normalizedPhone);
        if (AvatarHelper.isValidStoredAvatar(current.getAvatarUrl())) {
            patch.put("avatarUrl", current.getAvatarUrl());
        }

        FirebaseFirestore.getInstance()
                .collection(FirebaseRepository.COL_USERS)
                .document(current.getUid())
                .set(patch, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(current);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onSuccess(current);
                });
    }

    /**
     * Đổi mật khẩu cho tài khoản đăng nhập bằng Email / SĐT (xác thực lại mật khẩu hiện tại trước khi đổi).
     */
    public static void changePassword(Context context, String currentPassword, String newPassword, SimpleCallback callback) {
        if (newPassword == null || newPassword.length() < 6) {
            if (callback != null) callback.onError("Mật khẩu mới phải từ 6 ký tự trở lên.");
            return;
        }
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            if (callback != null) callback.onError("Chức năng đổi mật khẩu cần kết nối Firebase.");
            return;
        }
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        if (fbUser == null || fbUser.getEmail() == null || fbUser.getEmail().trim().isEmpty()) {
            if (callback != null) callback.onError("Chỉ hỗ trợ đổi mật khẩu cho tài khoản Email hoặc SĐT.");
            return;
        }
        if (currentPassword == null || currentPassword.isEmpty()) {
            if (callback != null) callback.onError("Vui lòng nhập mật khẩu hiện tại để xác nhận.");
            return;
        }

        AuthCredential credential = EmailAuthProvider.getCredential(fbUser.getEmail(), currentPassword);
        fbUser.reauthenticate(credential)
                .addOnSuccessListener(unused -> fbUser.updatePassword(newPassword)
                        .addOnSuccessListener(ok -> {
                            if (callback != null) callback.onSuccess("Đã đổi mật khẩu thành công!");
                        })
                        .addOnFailureListener(e -> {
                            if (callback != null) callback.onError(messageOrFallback(e));
                        }))
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError("Mật khẩu hiện tại không đúng hoặc phiên đã hết hạn: " + messageOrFallback(e));
                });
    }

    /**
     * Gửi email đặt lại mật khẩu cho tài khoản Email thật (không áp dụng cho SĐT ảo hoặc Social Login).
     */
    public static void sendPasswordResetForCurrentUser(Context context, SimpleCallback callback) {
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            if (callback != null) callback.onError("Cần cấu hình Firebase để gửi email đặt lại mật khẩu.");
            return;
        }
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        if (fbUser == null || fbUser.getEmail() == null || QuizValidator.isSyntheticPhoneEmail(fbUser.getEmail())) {
            if (callback != null) callback.onError("Tài khoản này không dùng email mật khẩu — hãy dùng mục Đổi mật khẩu trực tiếp.");
            return;
        }
        String email = fbUser.getEmail();
        FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess("Đã gửi liên kết đặt lại mật khẩu tới " + email);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError(messageOrFallback(e));
                });
    }

    /**
     * Xóa tài khoản hiện tại trên Firebase Auth & dọn hồ sơ trên Firestore.
     */
    public static void deleteCurrentAccount(Context context, SimpleCallback callback) {
        UserProfile current = new SessionManager(context).getCurrentUser();
        if (!FirebaseRepository.getInstance().isFirebaseConfigured(context)
                || current == null
                || current.getUid() == null
                || current.getUid().startsWith("guest_")
                || current.getUid().startsWith("mock_")) {
            signOut(context);
            if (callback != null) callback.onSuccess("Đã xóa phiên tài khoản trên thiết bị.");
            return;
        }

        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        String uid = current.getUid();
        if (fbUser == null) {
            signOut(context);
            if (callback != null) callback.onSuccess("Đã đăng xuất tài khoản.");
            return;
        }

        fbUser.delete()
                .addOnSuccessListener(unused -> {
                    FirebaseFirestore.getInstance()
                            .collection(FirebaseRepository.COL_USERS)
                            .document(uid)
                            .delete();
                    signOut(context);
                    if (callback != null) callback.onSuccess("Đã xóa tài khoản vĩnh viễn.");
                })
                .addOnFailureListener(e -> {
                    String msg = messageOrFallback(e);
                    if (msg.contains("REQUIRES_RECENT_LOGIN") || msg.contains("recent authentication")) {
                        if (callback != null) callback.onError("Vì lý do bảo mật, vui lòng đăng xuất rồi đăng nhập lại trước khi xóa tài khoản.");
                    } else if (callback != null) {
                        callback.onError(msg);
                    }
                });
    }

    public static void signOut(Context context) {
        new SessionManager(context).logout();
        if (FirebaseRepository.getInstance().isFirebaseConfigured(context)) {
            FirebaseAuth.getInstance().signOut();
        }
        try {
            if (FacebookSdk.isInitialized()) {
                LoginManager.getInstance().logOut();
            }
        } catch (Exception ignored) {
        }
    }

    private static String messageOrFallback(Exception error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Có lỗi khi kết nối dịch vụ xác thực."
                : message;
    }
}
