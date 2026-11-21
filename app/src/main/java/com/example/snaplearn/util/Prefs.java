package com.example.snaplearn.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Lưu các tuỳ chọn trong màn hình Cài đặt (giao diện sáng/tối, tốc độ giọng đọc). */
public final class Prefs {

    private static final String FILE = "snaplearn_prefs";
    private static final String KEY_THEME = "theme_mode";
    private static final String KEY_RATE = "speech_rate";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context c) {
        return sp(c).getInt(KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public static void setThemeMode(Context c, int mode) {
        sp(c).edit().putInt(KEY_THEME, mode).apply();
    }

    /** Tốc độ đọc: 0.7 chậm, 1.0 bình thường, 1.3 nhanh. */
    public static float getSpeechRate(Context c) {
        return sp(c).getFloat(KEY_RATE, 1.0f);
    }

    public static void setSpeechRate(Context c, float rate) {
        sp(c).edit().putFloat(KEY_RATE, rate).apply();
    }
}