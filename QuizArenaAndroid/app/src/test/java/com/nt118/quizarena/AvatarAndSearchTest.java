package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.utils.AvatarHelper;
import com.nt118.quizarena.utils.SearchHistoryManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Unit test cho hệ thống Avatar con vật ngẫu nhiên và lịch sử tìm kiếm gần đây.
 */
public class AvatarAndSearchTest {

    @Test
    public void randomAvatarKey_isAlwaysValidAnimalPreset() {
        assertTrue(AvatarHelper.getAllPresets().size() >= 10);
        for (int i = 0; i < 40; i++) {
            String key = AvatarHelper.pickRandomAvatarKey();
            assertTrue("Key phải hợp lệ: " + key, AvatarHelper.isAnimalKey(key));
            AvatarHelper.AnimalPreset preset = AvatarHelper.resolvePreset(key, "fallback");
            assertNotNull(preset);
            assertEquals(key, preset.toAvatarKey());
            assertFalse(preset.emoji.isEmpty());
        }
    }

    @Test
    public void resolvePreset_isDeterministicForLegacyAccountsWithoutAvatarKey() {
        AvatarHelper.AnimalPreset p1 = AvatarHelper.resolvePreset(null, "uid_popo_123");
        AvatarHelper.AnimalPreset p2 = AvatarHelper.resolvePreset("", "uid_popo_123");
        AvatarHelper.AnimalPreset p3 = AvatarHelper.resolvePreset("https://legacy.photo/a.png", "uid_popo_123");
        assertEquals(p1.id, p2.id);
        assertEquals(p1.id, p3.id);
        assertFalse(AvatarHelper.isAnimalKey("https://legacy.photo/a.png"));
    }

    @Test
    public void customGalleryPhotoKey_isRecognizedAsValidStoredAvatar() {
        String samplePhotoKey = AvatarHelper.PHOTO_PREFIX + "dGVzdF9pbWFnZV9ieXRlcw==";
        assertTrue(AvatarHelper.isCustomPhotoKey(samplePhotoKey));
        assertTrue(AvatarHelper.isValidStoredAvatar(samplePhotoKey));
        assertTrue(AvatarHelper.isValidStoredAvatar("animal:fox"));

        assertFalse(AvatarHelper.isCustomPhotoKey(AvatarHelper.PHOTO_PREFIX));
        assertFalse(AvatarHelper.isCustomPhotoKey("animal:fox"));
        assertFalse(AvatarHelper.isValidStoredAvatar(""));
        assertFalse(AvatarHelper.isValidStoredAvatar("https://example.com/pic.png"));
    }

    @Test
    public void mergeQueryList_deduplicatesMovesToTopAndRespectsLimit() {
        List<String> initial = Arrays.asList("Android", "TCP/IP", "Gemini AI", "NT118");

        List<String> afterDup = SearchHistoryManager.mergeQueryList(initial, "  tcp/ip  ", 10);
        assertEquals(4, afterDup.size());
        assertEquals("tcp/ip", afterDup.get(0));
        assertEquals("Android", afterDup.get(1));

        List<String> afterBlank = SearchHistoryManager.mergeQueryList(afterDup, "   ", 10);
        assertEquals(afterDup, afterBlank);

        List<String> capped = SearchHistoryManager.mergeQueryList(initial, "SQLite", 3);
        assertEquals(Arrays.asList("SQLite", "Android", "TCP/IP"), capped);
    }
}
