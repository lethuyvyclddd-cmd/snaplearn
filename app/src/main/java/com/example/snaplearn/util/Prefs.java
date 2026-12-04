package com.example.snaplearn.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/** Lưu các tuỳ chọn trong màn hình Cài đặt (giao diện sáng/tối, tốc độ giọng đọc). */
public final class Prefs {

    private static final String FILE = "snaplearn_prefs";
    private static final String KEY_THEME = "theme_mode";
    private static final String KEY_RATE = "speech_rate";
    private static final String KEY_ACCENT = "voice_accent";
    public static final String ACCENT_US = "us";
    public static final String ACCENT_UK = "uk";
    public static final String ACCENT_AU = "au";
    private static final String KEY_STUDY_DAYS = "study_days";
    private static final String KEY_REMINDER_ON = "reminder_on";
    private static final String KEY_REMINDER_HOUR = "reminder_hour";
    private static final String KEY_REMINDER_MIN = "reminder_min";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final int KEEP_DAYS = 400;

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

    /** Giọng đọc tiếng Anh: "us" (Mỹ), "uk" (Anh) hoặc "au" (Úc). */
    public static String getVoiceAccent(Context c) {
        return sp(c).getString(KEY_ACCENT, ACCENT_US);
    }

    public static void setVoiceAccent(Context c, String accent) {
        sp(c).edit().putString(KEY_ACCENT, accent).apply();
    }

    public static Locale accentLocale(String accent) {
        if (ACCENT_UK.equals(accent)) return Locale.UK;
        if (ACCENT_AU.equals(accent)) return Locale.forLanguageTag("en-AU");
        return Locale.US;
    }

    // ===== Ngày đã ôn tập (để tính chuỗi ngày học trong Thống kê) =====

    /** Số thứ tự ngày (theo múi giờ của máy) của một thời điểm. */
    public static long dayOf(long timeMillis) {
        return Math.floorDiv(timeMillis + TimeZone.getDefault().getOffset(timeMillis), DAY_MS);
    }

    /** Ghi nhận hôm nay có ôn tập (làm Quiz). */
    public static void markStudyDay(Context c) {
        long today = dayOf(System.currentTimeMillis());
        Set<Long> days = getStudyDays(c);
        if (!days.add(today)) return;
        Set<String> out = new HashSet<>();
        for (Long d : days) if (today - d < KEEP_DAYS) out.add(String.valueOf(d));
        sp(c).edit().putStringSet(KEY_STUDY_DAYS, out).apply();
    }

    public static Set<Long> getStudyDays(Context c) {
        Set<Long> days = new HashSet<>();
        for (String s : sp(c).getStringSet(KEY_STUDY_DAYS, new HashSet<>())) {
            try {
                days.add(Long.parseLong(s));
            } catch (NumberFormatException ignored) {
                // bỏ qua giá trị hỏng
            }
        }
        return days;
    }

    /** Dùng khi đăng xuất để tài khoản khác không thừa hưởng chuỗi ngày học. */
    public static void clearStudyDays(Context c) {
        sp(c).edit().remove(KEY_STUDY_DAYS).apply();
    }

    // ===== Nhắc học hàng ngày =====

    public static boolean isReminderOn(Context c) {
        return sp(c).getBoolean(KEY_REMINDER_ON, false);
    }

    public static void setReminderOn(Context c, boolean on) {
        sp(c).edit().putBoolean(KEY_REMINDER_ON, on).apply();
    }

    /** Giờ nhắc (0-23), mặc định 20 giờ. */
    public static int getReminderHour(Context c) {
        return sp(c).getInt(KEY_REMINDER_HOUR, 20);
    }

    public static int getReminderMinute(Context c) {
        return sp(c).getInt(KEY_REMINDER_MIN, 0);
    }

    public static void setReminderTime(Context c, int hour, int minute) {
        sp(c).edit().putInt(KEY_REMINDER_HOUR, hour).putInt(KEY_REMINDER_MIN, minute).apply();
    }
}
