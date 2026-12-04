package com.example.snaplearn.util;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TaskStackBuilder;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.snaplearn.R;
import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.SavedWordDao;
import com.example.snaplearn.ui.MainActivity;
import com.example.snaplearn.ui.QuizActivity;
import com.google.firebase.auth.FirebaseAuth;

/** Nhận báo thức hằng ngày: đặt lại báo thức cho ngày mai rồi hiện thông báo nhắc ôn tập. */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String ACTION = "com.example.snaplearn.ACTION_DAILY_REMINDER";
    private static final String CHANNEL_ID = "daily_reminder";
    private static final int NOTIFICATION_ID = 1;

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync(); // cần đọc database nên giữ receiver sống thêm chút
        AppDatabase.IO.execute(() -> {
            try {
                if (!Prefs.isReminderOn(app)) return;
                ReminderScheduler.schedule(app); // đặt lịch cho ngày mai trước, lỡ lỗi phía dưới vẫn còn nhắc
                if (shouldNotify(app)) notifyUser(app);
            } catch (Exception ignored) {
                // không để lỗi làm crash receiver
            } finally {
                pending.finish();
            }
        });
    }

    /** Chưa đăng nhập, hoặc hôm nay đã ôn rồi thì không làm phiền. */
    private static boolean shouldNotify(Context c) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return false;
        long today = Prefs.dayOf(System.currentTimeMillis());
        return !Prefs.getStudyDays(c).contains(today);
    }

    private static void notifyUser(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) return;

        SavedWordDao dao = AppDatabase.get(c).savedWordDao();
        int total = dao.count();
        int due = dao.countDue(System.currentTimeMillis());

        String text = total == 0 ? c.getString(R.string.notif_text_empty)
                : due > 0 ? c.getString(R.string.notif_text_due, due)
                : c.getString(R.string.notif_text_done);

        ensureChannel(c);

        // Chạm vào thông báo: mở Quiz (nếu đã có từ) với Màn hình chính ở phía sau để bấm Back vẫn hợp lý
        TaskStackBuilder stack = TaskStackBuilder.create(c).addNextIntent(new Intent(c, MainActivity.class));
        if (total > 0) stack.addNextIntent(new Intent(c, QuizActivity.class));
        PendingIntent open = stack.getPendingIntent(2002,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new NotificationCompat.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.notif_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();
        try {
            NotificationManagerCompat.from(c).notify(NOTIFICATION_ID, n);
        } catch (SecurityException ignored) {
            // quyền thông báo bị thu hồi giữa chừng
        }
    }

    private static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                c.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription(c.getString(R.string.notif_channel_desc));
        nm.createNotificationChannel(ch);
    }
}
