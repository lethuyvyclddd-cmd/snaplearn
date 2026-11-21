package com.example.snaplearn;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.example.snaplearn.util.Prefs;

/** Áp dụng giao diện sáng/tối đã chọn ngay khi app khởi động. */
public class SnapLearnApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(Prefs.getThemeMode(this));
    }
}