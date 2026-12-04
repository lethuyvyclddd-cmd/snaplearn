package com.example.snaplearn.util;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Báo thức bị hệ thống xóa khi khởi động lại máy, cập nhật app hoặc đổi giờ/múi giờ,
 * nên đặt lại ở đây nếu người dùng đang bật nhắc học.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Prefs.isReminderOn(context)) ReminderScheduler.schedule(context);
    }
}
