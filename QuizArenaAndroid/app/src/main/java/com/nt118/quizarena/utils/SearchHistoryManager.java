package com.nt118.quizarena.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lưu & đề xuất lịch sử tìm kiếm gần đây theo từng tài khoản (SharedPreferences).
 */
public class SearchHistoryManager {

    private static final String PREF_NAME = "quizarena_search_history_prefs";
    private static final String KEY_PREFIX = "recent_queries_";
    public static final int MAX_RECENT_ITEMS = 10;

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();
    private final Type listType = new TypeToken<List<String>>() {}.getType();

    public SearchHistoryManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public List<String> getRecentQueries(String uid) {
        String raw = prefs.getString(keyFor(uid), null);
        if (raw == null || raw.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            List<String> parsed = gson.fromJson(raw, listType);
            return parsed != null ? new ArrayList<>(parsed) : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void addQuery(String uid, String query) {
        List<String> updated = mergeQueryList(getRecentQueries(uid), query, MAX_RECENT_ITEMS);
        save(uid, updated);
    }

    public void removeQuery(String uid, String query) {
        if (query == null) return;
        List<String> current = getRecentQueries(uid);
        String target = query.trim().toLowerCase(Locale.ROOT);
        current.removeIf(item -> item != null && item.trim().toLowerCase(Locale.ROOT).equals(target));
        save(uid, current);
    }

    public void clearAll(String uid) {
        prefs.edit().remove(keyFor(uid)).apply();
    }

    private void save(String uid, List<String> queries) {
        prefs.edit().putString(keyFor(uid), gson.toJson(queries)).apply();
    }

    private String keyFor(String uid) {
        String safe = (uid == null || uid.trim().isEmpty()) ? "guest" : uid.trim();
        return KEY_PREFIX + safe;
    }

    /**
     * Hàm thuần để dễ unit test: thêm từ khóa mới lên đầu, loại trùng không phân biệt hoa thường, giới hạn số lượng.
     */
    public static List<String> mergeQueryList(List<String> existing, String newQuery, int maxItems) {
        List<String> result = new ArrayList<>();
        if (existing != null) {
            result.addAll(existing);
        }
        if (newQuery == null) return result;
        String cleaned = newQuery.trim();
        if (cleaned.isEmpty()) return result;

        String lower = cleaned.toLowerCase(Locale.ROOT);
        result.removeIf(item -> item == null || item.trim().isEmpty()
                || item.trim().toLowerCase(Locale.ROOT).equals(lower));
        result.add(0, cleaned);
        if (maxItems > 0 && result.size() > maxItems) {
            return new ArrayList<>(result.subList(0, maxItems));
        }
        return result;
    }
}
