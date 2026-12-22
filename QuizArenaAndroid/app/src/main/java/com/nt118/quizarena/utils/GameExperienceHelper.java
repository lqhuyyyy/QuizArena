package com.nt118.quizarena.utils;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import androidx.annotation.RawRes;

import com.nt118.quizarena.R;

import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bộ máy trải nghiệm trò chơi thực tế cho Solo Mode & Đấu trường:
 * - Đọc to (Android TextToSpeech tiếng Việt / tiếng Anh)
 * - Hiệu ứng âm thanh tổng hợp PCM mềm mại (đúng / sai / hoàn thành)
 * - Nhạc nền MP3 theo từng chủ đề (CC-BY 4.0 Kevin MacLeod / Incompetech) lặp mượt qua MediaPlayer,
 *   có fallback ambient synth an toàn nếu thiết bị không khởi tạo được decoder
 * - Phản hồi Meme vui nhộn sau mỗi câu trả lời
 */
public class GameExperienceHelper {

    public static final class MemeReaction {
        public final String tag;
        public final String title;
        public final String caption;
        public final boolean positive;

        public MemeReaction(String tag, String title, String caption, boolean positive) {
            this.tag = tag;
            this.title = title;
            this.caption = caption;
            this.positive = positive;
        }
    }

    private static final MemeReaction[] CORRECT_MEMES = {
            new MemeReaction("CHUẨN", "Đỉnh nóc kịch trần!", "Kiến thức vững như bàn thạch luôn.", true),
            new MemeReaction("TỐC ĐỘ", "Speedrun 10 điểm!", "Trả lời nhanh hơn cả tốc độ ánh sáng.", true),
            new MemeReaction("BÉN", "Out trình quá bạn ơi!", "Câu này không làm khó được bạn rồi.", true),
            new MemeReaction("COMBO", "Chuỗi phong độ cực cháy!", "Giữ nhịp này là quán quân chắc chắn.", true),
            new MemeReaction("PRO", "Học bài kỹ dữ ta!", "Chuẩn sách giáo khoa từng chữ một.", true)
    };

    private static final MemeReaction[] WRONG_MEMES = {
            new MemeReaction("SUÝT", "Ơ kìa, suýt nữa ăn điểm!", "Đọc nhanh giải thích để câu sau gỡ liền.", false),
            new MemeReaction("BẪY", "Cú lừa kinh điển!", "Đề gài nhẹ thôi, lần sau không dính nữa.", false),
            new MemeReaction("BÌNH TĨNH", "Chưa sao hết!", "Sai một câu để nhớ cả đời trước khi thi.", false),
            new MemeReaction("GỠ LẠI", "Tạm nhường 1 bước!", "Câu tiếp theo lấy lại phong độ ngay nhé.", false)
    };

    private static final Random RANDOM = new Random();
    private static final int SAMPLE_RATE = 22050;
    private static final float BGM_VOLUME = 0.28f;

    private final Context appContext;
    private final SessionManager sessionManager;
    private final ExecutorService sfxExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeech = null;

    private MediaPlayer bgmPlayer;
    private Thread bgmThread;
    private Runnable stopPreviewRunnable;
    private String currentBgmThemeId = null;
    private volatile boolean bgmRunning = false;

    public GameExperienceHelper(Context context) {
        this.appContext = context.getApplicationContext();
        this.sessionManager = new SessionManager(this.appContext);

        if (sessionManager.isReadAloudEnabled()) {
            initTts(this.appContext);
        }
    }

    @RawRes
    public static int resolveThemeBgmRes(String themeId) {
        String id = QuizThemeCatalog.resolve(themeId).id;
        if (QuizThemeCatalog.THEME_CHRISTMAS.equals(id)) {
            return R.raw.bgm_christmas;
        } else if (QuizThemeCatalog.THEME_OCEAN.equals(id)) {
            return R.raw.bgm_ocean;
        } else if (QuizThemeCatalog.THEME_FOREST.equals(id)) {
            return R.raw.bgm_forest;
        } else if (QuizThemeCatalog.THEME_SPACE.equals(id)) {
            return R.raw.bgm_space;
        }
        return R.raw.bgm_default;
    }

    public static String resolveThemeBgmTitle(String themeId) {
        String id = QuizThemeCatalog.resolve(themeId).id;
        if (QuizThemeCatalog.THEME_CHRISTMAS.equals(id)) {
            return "Jingle Bells Calm";
        } else if (QuizThemeCatalog.THEME_OCEAN.equals(id)) {
            return "With the Sea";
        } else if (QuizThemeCatalog.THEME_FOREST.equals(id)) {
            return "Garden Music";
        } else if (QuizThemeCatalog.THEME_SPACE.equals(id)) {
            return "Space 1990";
        }
        return "Deep Relaxation";
    }

    private void initTts(Context appCtx) {
        try {
            tts = new TextToSpeech(appCtx, status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    Locale locale = "English".equalsIgnoreCase(sessionManager.getLanguage())
                            ? Locale.US : new Locale("vi", "VN");
                    int res = tts.setLanguage(locale);
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.getDefault());
                    }
                    tts.setSpeechRate(1.02f);
                    ttsReady = true;
                    if (pendingSpeech != null) {
                        String text = pendingSpeech;
                        pendingSpeech = null;
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qa_q");
                    }
                }
            });
        } catch (Exception ignored) {
            ttsReady = false;
        }
    }

    public void speakQuestion(String questionText) {
        if (!sessionManager.isReadAloudEnabled() || questionText == null || questionText.trim().isEmpty()) {
            return;
        }
        String clean = questionText.trim();
        if (ttsReady && tts != null) {
            try {
                tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "qa_q");
            } catch (Exception ignored) {}
        } else {
            pendingSpeech = clean;
        }
    }

    public void stopSpeaking() {
        pendingSpeech = null;
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {}
        }
    }

    public void playCorrectSfx() {
        if (!sessionManager.isSfxEnabled()) return;
        playToneSequence(new double[]{523.25, 659.25, 783.99}, 85, 0.22);
    }

    public void playWrongSfx() {
        if (!sessionManager.isSfxEnabled()) return;
        playToneSequence(new double[]{329.63, 261.63}, 125, 0.18);
    }

    public void playFinishSfx() {
        if (!sessionManager.isSfxEnabled()) return;
        playToneSequence(new double[]{523.25, 659.25, 783.99, 1046.50}, 110, 0.24);
    }

    public boolean isMemeEnabled() {
        return sessionManager.isMemeEnabled();
    }

    public static MemeReaction pickMemeReaction(boolean correct, int streak) {
        if (correct) {
            if (streak >= 3) {
                return new MemeReaction("STREAK x" + streak, "Chuỗi " + streak + " câu chuẩn xác!", "Không ai cản nổi bạn lúc này.", true);
            }
            return CORRECT_MEMES[RANDOM.nextInt(CORRECT_MEMES.length)];
        }
        return WRONG_MEMES[RANDOM.nextInt(WRONG_MEMES.length)];
    }

    public synchronized void startBackgroundMusic() {
        if (!sessionManager.isBgMusicEnabled()) {
            stopBackgroundMusic();
            return;
        }
        final String themeId = QuizThemeCatalog.resolve(sessionManager.getGameThemeId()).id;
        if (bgmRunning && themeId.equals(currentBgmThemeId)) {
            return;
        }
        stopBackgroundMusic();
        startBgmTrack(themeId);
    }

    /** Phát nghe thử nhạc nền MP3 của chủ đề trong một khoảng thời gian ngắn rồi tự tắt. */
    public synchronized void previewThemeMusic(String themeId, long durationMs) {
        stopBackgroundMusic();
        String resolvedId = QuizThemeCatalog.resolve(themeId).id;
        startBgmTrack(resolvedId);
        if (durationMs > 0L) {
            stopPreviewRunnable = this::stopBackgroundMusic;
            mainHandler.postDelayed(stopPreviewRunnable, durationMs);
        }
    }

    private void startBgmTrack(String themeId) {
        bgmRunning = true;
        currentBgmThemeId = themeId;
        try {
            MediaPlayer mp = MediaPlayer.create(appContext, resolveThemeBgmRes(themeId));
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(BGM_VOLUME, BGM_VOLUME);
                mp.start();
                bgmPlayer = mp;
                return;
            }
        } catch (Exception ignored) {
            releaseBgmPlayerOnly();
        }
        // Fallback sang vòng hợp âm tổng hợp nếu thiết bị không khởi tạo được MediaPlayer
        bgmThread = new Thread(() -> runAmbientLoop(themeId), "QuizArena-BGM");
        bgmThread.setDaemon(true);
        bgmThread.start();
    }

    private void releaseBgmPlayerOnly() {
        if (bgmPlayer != null) {
            try {
                if (bgmPlayer.isPlaying()) {
                    bgmPlayer.stop();
                }
            } catch (Exception ignored) {}
            try {
                bgmPlayer.release();
            } catch (Exception ignored) {}
            bgmPlayer = null;
        }
    }

    public synchronized void stopBackgroundMusic() {
        if (stopPreviewRunnable != null) {
            mainHandler.removeCallbacks(stopPreviewRunnable);
            stopPreviewRunnable = null;
        }
        bgmRunning = false;
        currentBgmThemeId = null;
        releaseBgmPlayerOnly();
        if (bgmThread != null) {
            bgmThread.interrupt();
            bgmThread = null;
        }
    }

    public void release() {
        stopBackgroundMusic();
        stopSpeaking();
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Exception ignored) {}
            tts = null;
        }
        sfxExecutor.shutdownNow();
    }

    private void playToneSequence(double[] freqs, int noteMs, double gain) {
        sfxExecutor.execute(() -> {
            AudioTrack track = null;
            try {
                int samplesPerNote = (SAMPLE_RATE * noteMs) / 1000;
                int totalSamples = samplesPerNote * freqs.length;
                short[] pcm = new short[totalSamples];
                int idx = 0;
                for (double f : freqs) {
                    for (int i = 0; i < samplesPerNote; i++) {
                        double env = Math.sin(Math.PI * i / samplesPerNote);
                        double sample = Math.sin(2.0 * Math.PI * f * i / SAMPLE_RATE) * env * gain;
                        pcm[idx++] = (short) (sample * Short.MAX_VALUE);
                    }
                }
                int bufferBytes = totalSamples * 2;
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                track.write(pcm, 0, pcm.length);
                track.play();
                Thread.sleep((long) noteMs * freqs.length + 40L);
            } catch (Exception ignored) {
            } finally {
                if (track != null) {
                    try {
                        track.stop();
                        track.release();
                    } catch (Exception ignored) {}
                }
            }
        });
    }

    private void runAmbientLoop(String themeId) {
        AudioTrack track = null;
        try {
            // Giai điệu pentatonic dịu nhẹ đặc trưng cho từng chủ đề
            double[][] chords = resolveThemeChords(themeId);
            int noteSamples = (int) (SAMPLE_RATE * 1.45);
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int bufBytes = Math.max(minBuf, 4096);

            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();

            short[] chunk = new short[1024];
            int chordIndex = 0;
            while (bgmRunning && !Thread.currentThread().isInterrupted()) {
                double[] chord = chords[chordIndex % chords.length];
                chordIndex++;
                int generated = 0;
                while (generated < noteSamples && bgmRunning && !Thread.currentThread().isInterrupted()) {
                    int len = Math.min(chunk.length, noteSamples - generated);
                    for (int i = 0; i < len; i++) {
                        int pos = generated + i;
                        double env = Math.sin(Math.PI * pos / noteSamples);
                        double t = (double) pos / SAMPLE_RATE;
                        double mix = 0.0;
                        for (double f : chord) {
                            mix += Math.sin(2.0 * Math.PI * f * t);
                        }
                        double val = (mix / chord.length) * env * 0.045;
                        chunk[i] = (short) (val * Short.MAX_VALUE);
                    }
                    track.write(chunk, 0, len);
                    generated += len;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (track != null) {
                try {
                    track.stop();
                    track.release();
                } catch (Exception ignored) {}
            }
        }
    }

    private double[][] resolveThemeChords(String themeId) {
        if (QuizThemeCatalog.THEME_CHRISTMAS.equals(themeId)) {
            return new double[][]{{392.0, 493.88, 587.33}, {329.63, 440.0, 523.25}, {349.23, 440.0, 523.25}, {392.0, 493.88, 659.25}};
        } else if (QuizThemeCatalog.THEME_OCEAN.equals(themeId)) {
            return new double[][]{{220.0, 329.63, 392.0}, {196.0, 293.66, 392.0}, {174.61, 261.63, 349.23}, {196.0, 293.66, 329.63}};
        } else if (QuizThemeCatalog.THEME_FOREST.equals(themeId)) {
            return new double[][]{{261.63, 329.63, 392.0}, {293.66, 392.0, 440.0}, {220.0, 329.63, 440.0}, {261.63, 329.63, 392.0}};
        } else if (QuizThemeCatalog.THEME_SPACE.equals(themeId)) {
            return new double[][]{{196.0, 293.66, 440.0}, {220.0, 329.63, 493.88}, {164.81, 246.94, 392.0}, {196.0, 293.66, 392.0}};
        }
        return new double[][]{{261.63, 329.63, 392.0}, {220.0, 261.63, 329.63}, {174.61, 261.63, 329.63}, {196.0, 293.66, 392.0}};
    }
}
