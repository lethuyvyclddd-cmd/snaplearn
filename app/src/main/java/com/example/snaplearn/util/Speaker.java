package com.example.snaplearn.util;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import java.util.Locale;

/** Đọc từ tiếng Anh bằng TextToSpeech. Dùng singleton để tránh tạo/shutdown liên tục. */
public class Speaker {

    private static final String TAG = "Speaker";
    private static Speaker instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile TextToSpeech tts;
    /** TTS đã khởi tạo xong (thành công hoặc thất bại). */
    private volatile boolean initDone = false;
    /** TTS dùng được với giọng tiếng Anh. */
    private volatile boolean ready = false;

    private Speaker(Context context) {
        appContext = context.getApplicationContext();
        tts = new TextToSpeech(appContext, this::onInit);
    }

    private void onInit(int status) {
        TextToSpeech engine = tts;
        if (engine == null) {
            // callback chạy trước khi constructor kịp gán biến tts: thử lại ở vòng lặp sau
            mainHandler.post(() -> onInit(status));
            return;
        }
        if (status == TextToSpeech.SUCCESS) {
            engine.setSpeechRate(Prefs.getSpeechRate(appContext));
            applyAccent();
            if (!ready) Log.w(TAG, "Không hỗ trợ giọng tiếng Anh");
        } else {
            Log.w(TAG, "Khởi tạo TTS thất bại, status=" + status);
        }
        initDone = true;
    }

    /** Lấy instance dùng chung cho toàn app */
    public static synchronized Speaker getInstance(Context context) {
        if (instance == null) {
            instance = new Speaker(context.getApplicationContext());
        }
        return instance;
    }

    /**
     * Áp dụng giọng tiếng Anh đã chọn trong Cài đặt (Mỹ, Anh, Úc).
     *
     * @return true nếu máy có đúng giọng đó. Nếu thiếu thì tự quay về giọng Mỹ (hoặc giọng
     * tiếng Anh mặc định) để vẫn đọc được, và trả về false để màn hình báo cho người dùng.
     */
    public boolean applyAccent() {
        TextToSpeech engine = tts;
        if (engine == null) return false;
        Locale want = Prefs.accentLocale(Prefs.getVoiceAccent(appContext));
        int r = engine.setLanguage(want);
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            int fallback = engine.setLanguage(Locale.US);
            ready = fallback != TextToSpeech.LANG_MISSING_DATA && fallback != TextToSpeech.LANG_NOT_SUPPORTED;
            return false;
        }
        ready = true;
        return Locale.US.equals(want) || r >= TextToSpeech.LANG_COUNTRY_AVAILABLE;
    }

    /** @return true nếu TTS đã sẵn sàng đọc tiếng Anh */
    public boolean isReady() {
        return ready && tts != null;
    }

    /**
     * @return true nếu đã khởi tạo xong mà vẫn không đọc được (máy thiếu giọng tiếng Anh hoặc
     * TTS lỗi). Khi TTS còn đang khởi tạo thì trả về false để màn hình chờ thêm một chút.
     */
    public boolean isUnavailable() {
        return initDone && !isReady();
    }

    /** @return false nếu máy chưa có giọng đọc tiếng Anh hoặc TTS chưa sẵn sàng */
    public boolean speak(String text) {
        TextToSpeech engine = tts;
        if (!ready || engine == null || text == null || text.isEmpty()) return false;
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "snaplearn");
        return true;
    }

    /** Đổi tốc độ đọc (0.7 chậm, 1.0 bình thường, 1.3 nhanh). */
    public void setSpeechRate(float rate) {
        TextToSpeech engine = tts;
        if (engine != null) engine.setSpeechRate(rate);
    }

    public void stop() {
        TextToSpeech engine = tts;
        if (engine != null) engine.stop();
    }

    /**
     * Chỉ nên gọi khi app thật sự thoát (ví dụ MainActivity.onDestroy).
     * Không gọi trong onDestroy của các Activity khác.
     */
    public void shutdown() {
        TextToSpeech engine = tts;
        if (engine != null) {
            engine.stop();
            engine.shutdown();
            tts = null;
            ready = false;
            initDone = false;
        }
        synchronized (Speaker.class) {
            if (instance == this) instance = null;
        }
    }
}