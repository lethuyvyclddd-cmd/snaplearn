package com.example.snaplearn.util;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * Đặt báo thức nhắc học hằng ngày bằng AlarmManager.
 *
 * <p>Dùng báo thức không chính xác tuyệt đối ({@code setAndAllowWhileIdle}) nên không cần xin quyền
 * báo thức chính xác; thông báo có thể trễ vài phút, chấp nhận được với nhắc học. Mỗi lần báo thức
 * nổ, {@link ReminderReceiver} tự đặt lại báo thức cho ngày hôm sau.
 */
public final class ReminderScheduler {

    private static final int REQUEST_CODE = 1001;

    private ReminderScheduler() {}

    private static PendingIntent pendingIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ReminderReceiver.ACTION);
        return PendingIntent.getBroadcast(c, REQUEST_CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Đặt (hoặc đặt lại) báo thức theo giờ trong Prefs. Báo thức cũ bị thay thế, không bị trùng. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = ReminderTime.next(Prefs.getReminderHour(app), Prefs.getReminderMinute(app),
                System.currentTimeMillis());
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(app));
    }

    public static void cancel(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pendingIntent(app));
    }
}
