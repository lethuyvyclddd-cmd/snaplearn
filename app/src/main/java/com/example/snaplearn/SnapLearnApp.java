package com.example.snaplearn;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.example.snaplearn.util.Prefs;
import com.google.firebase.FirebaseApp;

/** Áp dụng giao diện sáng/tối đã chọn và bật App Check (bảo vệ lời gọi AI) ngay khi app khởi động. */
public class SnapLearnApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(Prefs.getThemeMode(this));
        FirebaseApp.initializeApp(this);
        AppCheckSetup.install();
    }
}