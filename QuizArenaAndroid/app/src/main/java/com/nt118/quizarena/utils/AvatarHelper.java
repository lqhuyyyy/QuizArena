package com.nt118.quizarena.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.util.Base64;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.model.UserProfile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Hệ thống Avatar Quiz Arena:
 * - Hỗ trợ 12 Avatar con vật mặc định dễ thương (tự động random khi tạo tài khoản mới)
 * - Hỗ trợ chọn ảnh đại diện từ Thư viện ảnh (crop vuông 160x160 nén JPEG base64 lưu đồng bộ SessionManager & Firestore)
 */
public final class AvatarHelper {

    public static final String PREFIX = "animal:";
    public static final String PHOTO_PREFIX = "photo:";

    public static final class AnimalPreset {
        public final String id;
        public final String emoji;
        public final String label;
        public final int bgColorLight;
        public final int bgColorDark;

        public AnimalPreset(String id, String emoji, String label, int bgColorLight, int bgColorDark) {
            this.id = id;
            this.emoji = emoji;
            this.label = label;
            this.bgColorLight = bgColorLight;
            this.bgColorDark = bgColorDark;
        }

        public String toAvatarKey() {
            return PREFIX + id;
        }
    }

    private static final List<AnimalPreset> PRESETS = Arrays.asList(
            new AnimalPreset("fox", "🦊", "Cáo", 0xFFFFEFE6, 0xFF3A2218),
            new AnimalPreset("panda", "🐼", "Gấu trúc", 0xFFEEF2F6, 0xFF262A34),
            new AnimalPreset("cat", "🐱", "Mèo", 0xFFFFF4DC, 0xFF382C16),
            new AnimalPreset("dog", "🐶", "Cún", 0xFFFCEEE3, 0xFF362419),
            new AnimalPreset("rabbit", "🐰", "Thỏ", 0xFFFDEBF3, 0xFF381E2B),
            new AnimalPreset("lion", "🦁", "Sư tử", 0xFFFFF1D6, 0xFF3A2B14),
            new AnimalPreset("koala", "🐨", "Koala", 0xFFEDF2F7, 0xFF242B35),
            new AnimalPreset("tiger", "🐯", "Hổ", 0xFFFFEED9, 0xFF3A2614),
            new AnimalPreset("frog", "🐸", "Ếch", 0xFFE6F9EC, 0xFF183422),
            new AnimalPreset("owl", "🦉", "Cú mèo", 0xFFF3ECFF, 0xFF2A203A),
            new AnimalPreset("penguin", "🐧", "Cánh cụt", 0xFFE6F4FE, 0xFF182C3C),
            new AnimalPreset("unicorn", "🦄", "Kỳ lân", 0xFFFBE9FF, 0xFF351D3B)
    );

    private static final Random RANDOM = new Random();
    private static final LruCache<String, Bitmap> PHOTO_CACHE = new LruCache<>(16);

    private AvatarHelper() {}

    public static List<AnimalPreset> getAllPresets() {
        return PRESETS;
    }

    /** Chọn ngẫu nhiên 1 mã avatar con vật khi tạo tài khoản mới. */
    public static String pickRandomAvatarKey() {
        return PRESETS.get(RANDOM.nextInt(PRESETS.size())).toAvatarKey();
    }

    /** Kiểm tra chuỗi có phải mã avatar con vật hợp lệ hay không. */
    public static boolean isAnimalKey(String avatarValue) {
        if (avatarValue == null || !avatarValue.startsWith(PREFIX)) return false;
        String id = avatarValue.substring(PREFIX.length()).trim();
        for (AnimalPreset preset : PRESETS) {
            if (preset.id.equals(id)) return true;
        }
        return false;
    }

    /** Kiểm tra chuỗi có phải ảnh đại diện chọn từ thư viện hay không. */
    public static boolean isCustomPhotoKey(String avatarValue) {
        return avatarValue != null && avatarValue.startsWith(PHOTO_PREFIX) && avatarValue.length() > PHOTO_PREFIX.length() + 16;
    }

    public static boolean isValidStoredAvatar(String avatarValue) {
        return isAnimalKey(avatarValue) || isCustomPhotoKey(avatarValue);
    }

    /** Đọc ảnh từ thư viện, cắt vuông trung tâm 160x160 và nén JPEG gọn để lưu đồng bộ Session + Firestore. */
    public static String encodeUriToPhotoKey(Context context, Uri imageUri) {
        if (context == null || imageUri == null) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = context.getContentResolver().openInputStream(imageUri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int sample = 1;
            int minDim = Math.min(bounds.outWidth, bounds.outHeight);
            while (minDim / (sample * 2) >= 240) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream is = context.getContentResolver().openInputStream(imageUri)) {
                if (is == null) return null;
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) return null;

            int side = Math.min(decoded.getWidth(), decoded.getHeight());
            int x = (decoded.getWidth() - side) / 2;
            int y = (decoded.getHeight() - side) / 2;
            Bitmap square = Bitmap.createBitmap(decoded, x, y, side, side);
            if (square != decoded) decoded.recycle();

            Bitmap scaled = Bitmap.createScaledBitmap(square, 160, 160, true);
            if (scaled != square) square.recycle();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos);
            String b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
            String key = PHOTO_PREFIX + b64;
            PHOTO_CACHE.put(key, scaled);
            return key;
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap decodePhotoBitmap(String avatarValue) {
        if (!isCustomPhotoKey(avatarValue)) return null;
        Bitmap cached = PHOTO_CACHE.get(avatarValue);
        if (cached != null && !cached.isRecycled()) return cached;
        try {
            byte[] bytes = Base64.decode(avatarValue.substring(PHOTO_PREFIX.length()), Base64.DEFAULT);
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp != null) {
                PHOTO_CACHE.put(avatarValue, bmp);
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Lấy preset con vật theo mã đã lưu; nếu tài khoản cũ chưa có mã con vật thì
     * sinh ổn định theo seed (UID hoặc tên) để không bị nhảy lung tung mỗi lần mở.
     */
    public static AnimalPreset resolvePreset(String avatarValue, String fallbackSeed) {
        if (avatarValue != null && avatarValue.startsWith(PREFIX)) {
            String id = avatarValue.substring(PREFIX.length()).trim();
            for (AnimalPreset preset : PRESETS) {
                if (preset.id.equals(id)) {
                    return preset;
                }
            }
        }
        int hash = fallbackSeed != null ? (fallbackSeed.hashCode() & 0x7fffffff) : 0;
        return PRESETS.get(hash % PRESETS.size());
    }

    public static String resolveStoredAvatarKey(Context context) {
        SessionManager sm = new SessionManager(context);
        UserProfile user = sm.getCurrentUser();
        String existing = user != null ? user.getAvatarUrl() : null;
        if (isValidStoredAvatar(existing)) {
            return existing;
        }
        AnimalPreset preset = resolveForCurrentUser(context);
        return preset.toAvatarKey();
    }

    /**
     * Đảm bảo tài khoản hiện tại luôn có mã avatar con vật dự phòng hợp lệ trong SessionManager.
     */
    public static AnimalPreset resolveForCurrentUser(Context context) {
        SessionManager sm = new SessionManager(context);
        UserProfile user = sm.getCurrentUser();
        String existing = user != null ? user.getAvatarUrl() : null;
        if (isAnimalKey(existing)) {
            return resolvePreset(existing, user.getUid());
        }
        String seed = (user != null && user.getUid() != null && !user.getUid().isEmpty())
                ? user.getUid()
                : "quizarena_guest";
        AnimalPreset preset = resolvePreset(null, seed);
        if (user != null && !isCustomPhotoKey(existing)) {
            user.setAvatarUrl(preset.toAvatarKey());
            sm.saveUser(user);
        }
        return preset;
    }

    /** Hiển thị ảnh thư viện (nếu user đã chọn ảnh) hoặc avatar con vật mặc định. */
    public static void bindAvatar(
            TextView emojiView,
            ImageView photoView,
            View containerView,
            String avatarValue,
            String fallbackSeed,
            boolean darkMode
    ) {
        Bitmap customBmp = decodePhotoBitmap(avatarValue);
        if (customBmp != null && photoView != null) {
            photoView.setImageBitmap(customBmp);
            photoView.setVisibility(View.VISIBLE);
            if (emojiView != null) emojiView.setVisibility(View.GONE);
            return;
        }
        if (photoView != null) {
            photoView.setVisibility(View.GONE);
            photoView.setImageDrawable(null);
        }
        if (emojiView != null) {
            emojiView.setVisibility(View.VISIBLE);
        }
        bindAvatar(emojiView, containerView, resolvePreset(avatarValue, fallbackSeed), darkMode);
    }

    public static void bindAvatar(TextView emojiView, View containerView, AnimalPreset preset, boolean darkMode) {
        if (preset == null) preset = PRESETS.get(0);
        if (emojiView != null) {
            emojiView.setText(preset.emoji);
            emojiView.setTextColor(Color.WHITE);
        }
        int bg = darkMode ? preset.bgColorDark : preset.bgColorLight;
        if (containerView instanceof MaterialCardView) {
            ((MaterialCardView) containerView).setCardBackgroundColor(bg);
        } else if (containerView != null) {
            containerView.setBackgroundTintList(ColorStateList.valueOf(bg));
        }
    }
}
