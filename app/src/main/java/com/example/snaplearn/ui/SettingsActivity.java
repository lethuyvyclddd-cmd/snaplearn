package com.example.snaplearn.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;

import com.example.snaplearn.R;
import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.CloudSync;
import com.example.snaplearn.data.HistoryItem;
import com.example.snaplearn.data.SavedWord;
import com.example.snaplearn.util.Prefs;
import com.example.snaplearn.util.ReminderScheduler;
import com.example.snaplearn.util.Speaker;
import com.example.snaplearn.util.UserUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.io.File;
import java.util.List;
import java.util.Locale;

/** Cài đặt: giao diện, giọng đọc, dữ liệu và tài khoản. */
public class SettingsActivity extends AppCompatActivity {

    private static final float RATE_SLOW = 0.7f;
    private static final float RATE_NORMAL = 1.0f;
    private static final float RATE_FAST = 1.3f;

    private FirebaseUser user;
    private TextView tvAccountName, tvAccountEmail;
    private MaterialButton btnSync;
    private Speaker speaker;
    private MaterialSwitch switchReminder;
    private MaterialButton btnReminderTime;
    private boolean updatingReminderUi; // true khi tự đặt trạng thái công tắc bằng code, không phải người dùng bấm

    /** Hộp xin quyền thông báo (Android 13+). Phải khai báo trước khi Activity bắt đầu. */
    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    enableReminder();
                } else {
                    setReminderSwitch(false);
                    Toast.makeText(this, R.string.set_reminder_denied, Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { // chưa đăng nhập thì không có gì để cài đặt
            finish();
            return;
        }
        setContentView(R.layout.activity_settings);
        speaker = Speaker.getInstance(this);

        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        tvAccountName = findViewById(R.id.tvAccountName);
        tvAccountEmail = findViewById(R.id.tvAccountEmail);
        btnSync = findViewById(R.id.btnSync);

        setupTheme();
        setupLanguage();
        setupVoice();
        setupReminder();
        setupData();
        setupAccount();
        showVersion();
    }

    // ---------------------------------------------------------------- Giao diện

    private void setupTheme() {
        RadioGroup rg = findViewById(R.id.rgTheme);
        int mode = Prefs.getThemeMode(this);
        rg.check(mode == AppCompatDelegate.MODE_NIGHT_NO ? R.id.rbThemeLight
                : mode == AppCompatDelegate.MODE_NIGHT_YES ? R.id.rbThemeDark
                : R.id.rbThemeSystem);
        rg.setOnCheckedChangeListener((group, id) -> {
            int m = id == R.id.rbThemeLight ? AppCompatDelegate.MODE_NIGHT_NO
                    : id == R.id.rbThemeDark ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            Prefs.setThemeMode(this, m);
            AppCompatDelegate.setDefaultNightMode(m); // tự vẽ lại các màn hình đang mở
        });
    }

    // ---------------------------------------------------------------- Ngôn ngữ giao diện

    private void setupLanguage() {
        RadioGroup rg = findViewById(R.id.rgLanguage);
        LocaleListCompat current = AppCompatDelegate.getApplicationLocales();
        String lang = current.isEmpty() || current.get(0) == null ? "" : current.get(0).getLanguage();
        rg.check("vi".equals(lang) ? R.id.rbLangVi : "en".equals(lang) ? R.id.rbLangEn : R.id.rbLangSystem);
        rg.setOnCheckedChangeListener((group, id) -> {
            String tag = id == R.id.rbLangVi ? "vi" : id == R.id.rbLangEn ? "en" : ""; // "" = theo hệ thống
            // AppCompat tự lưu lựa chọn và tạo lại các màn hình đang mở bằng ngôn ngữ mới
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
        });
    }

    // ---------------------------------------------------------------- Giọng đọc

    private void setupVoice() {
        RadioGroup ra = findViewById(R.id.rgAccent);
        String accent = Prefs.getVoiceAccent(this);
        ra.check(Prefs.ACCENT_UK.equals(accent) ? R.id.rbAccentUk
                : Prefs.ACCENT_AU.equals(accent) ? R.id.rbAccentAu : R.id.rbAccentUs);
        ra.setOnCheckedChangeListener((group, id) -> {
            String a = id == R.id.rbAccentUk ? Prefs.ACCENT_UK
                    : id == R.id.rbAccentAu ? Prefs.ACCENT_AU : Prefs.ACCENT_US;
            Prefs.setVoiceAccent(this, a);
            boolean exact = speaker.applyAccent();
            if (!exact) {
                int label = Prefs.ACCENT_UK.equals(a) ? R.string.set_accent_uk
                        : Prefs.ACCENT_AU.equals(a) ? R.string.set_accent_au : R.string.set_accent_us;
                Toast.makeText(this, getString(R.string.msg_accent_missing, getString(label)),
                        Toast.LENGTH_LONG).show();
            }
            speaker.speak(getString(R.string.set_voice_sample)); // nghe thử ngay bằng giọng vừa chọn
        });

        RadioGroup rg = findViewById(R.id.rgSpeed);
        float rate = Prefs.getSpeechRate(this);
        rg.check(rate < 0.85f ? R.id.rbSlow : rate > 1.15f ? R.id.rbFast : R.id.rbNormal);
        rg.setOnCheckedChangeListener((group, id) -> {
            float r = id == R.id.rbSlow ? RATE_SLOW : id == R.id.rbFast ? RATE_FAST : RATE_NORMAL;
            Prefs.setSpeechRate(this, r);
            speaker.setSpeechRate(r);
        });

        findViewById(R.id.btnTestVoice).setOnClickListener(v -> {
            if (!speaker.speak(getString(R.string.set_voice_sample))) {
                Toast.makeText(this, R.string.msg_no_tts, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ---------------------------------------------------------------- Nhắc học

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private String reminderTimeText() {
        return String.format(Locale.getDefault(), "%02d:%02d",
                Prefs.getReminderHour(this), Prefs.getReminderMinute(this));
    }

    private void setReminderSwitch(boolean on) {
        updatingReminderUi = true;
        switchReminder.setChecked(on);
        updatingReminderUi = false;
        btnReminderTime.setEnabled(on);
    }

    private void setupReminder() {
        switchReminder = findViewById(R.id.switchReminder);
        btnReminderTime = findViewById(R.id.btnReminderTime);
        btnReminderTime.setText(reminderTimeText());

        // Đang bật mà hệ thống đã thu hồi quyền thông báo thì hiển thị là tắt cho đúng thực tế
        boolean on = Prefs.isReminderOn(this) && hasNotificationPermission();
        setReminderSwitch(on);
        if (on) ReminderScheduler.schedule(this); // bảo đảm báo thức luôn còn

        switchReminder.setOnCheckedChangeListener((button, checked) -> {
            if (updatingReminderUi) return;
            if (!checked) {
                Prefs.setReminderOn(this, false);
                ReminderScheduler.cancel(this);
                btnReminderTime.setEnabled(false);
                Toast.makeText(this, R.string.set_reminder_off, Toast.LENGTH_SHORT).show();
            } else if (hasNotificationPermission()) {
                enableReminder();
            } else {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        });

        btnReminderTime.setOnClickListener(v -> {
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_24H)
                    .setHour(Prefs.getReminderHour(this))
                    .setMinute(Prefs.getReminderMinute(this))
                    .setTitleText(R.string.set_reminder_pick)
                    .build();
            picker.addOnPositiveButtonClickListener(x -> {
                Prefs.setReminderTime(this, picker.getHour(), picker.getMinute());
                btnReminderTime.setText(reminderTimeText());
                if (Prefs.isReminderOn(this)) {
                    ReminderScheduler.schedule(this); // đặt lại theo giờ mới
                    Toast.makeText(this, getString(R.string.set_reminder_on, reminderTimeText()),
                            Toast.LENGTH_SHORT).show();
                }
            });
            picker.show(getSupportFragmentManager(), "reminder_time");
        });
    }

    private void enableReminder() {
        Prefs.setReminderOn(this, true);
        ReminderScheduler.schedule(this);
        setReminderSwitch(true);
        Toast.makeText(this, getString(R.string.set_reminder_on, reminderTimeText()),
                Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- Dữ liệu

    private void setupData() {
        btnSync.setOnClickListener(v -> {
            btnSync.setEnabled(false);
            btnSync.setText(R.string.set_syncing);
            CloudSync.pullAll(this, () -> {
                btnSync.setEnabled(true);
                btnSync.setText(R.string.set_sync);
                Toast.makeText(this, R.string.set_sync_done, Toast.LENGTH_SHORT).show();
            });
        });

        findViewById(R.id.btnClearHistory).setOnClickListener(v ->
                confirm(R.string.set_clear_history, R.string.set_clear_history_msg, R.string.btn_delete,
                        this::clearHistory));
        findViewById(R.id.btnClearNotebook).setOnClickListener(v ->
                confirm(R.string.set_clear_notebook, R.string.set_clear_notebook_msg, R.string.btn_delete,
                        this::clearNotebook));
    }

    private void confirm(int title, int message, int positive, Runnable onYes) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(positive, (d, w) -> onYes.run())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void clearHistory() {
        AppDatabase.IO.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            List<HistoryItem> all = db.historyDao().getAll();
            for (HistoryItem h : all) {
                if (h.imagePath != null) new File(h.imagePath).delete();
            }
            CloudSync.deleteHistories(all); // đồng bộ Firestore
            db.historyDao().clear();
            runOnUiThread(() -> Toast.makeText(this, R.string.set_cleared, Toast.LENGTH_SHORT).show());
        });
    }

    private void clearNotebook() {
        AppDatabase.IO.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            List<SavedWord> all = db.savedWordDao().getAll();
            for (SavedWord w : all) {
                if (w.imagePath != null) new File(w.imagePath).delete();
                CloudSync.deleteWord(w); // đồng bộ Firestore
            }
            db.savedWordDao().clear();
            runOnUiThread(() -> Toast.makeText(this, R.string.set_cleared, Toast.LENGTH_SHORT).show());
        });
    }

    // ---------------------------------------------------------------- Tài khoản

    private void setupAccount() {
        bindAccount();
        findViewById(R.id.btnChangeName).setOnClickListener(v -> showChangeNameDialog());
        findViewById(R.id.btnChangePassword).setOnClickListener(v -> {
            final String email = user.getEmail();
            if (email == null || email.isEmpty()) return;
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.set_change_password)
                    .setMessage(getString(R.string.set_password_msg, email))
                    .setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.set_send, (d, w) ->
                            FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                                    .addOnSuccessListener(x -> Toast.makeText(this,
                                            getString(R.string.reset_sent, email), Toast.LENGTH_LONG).show())
                                    .addOnFailureListener(e -> Toast.makeText(this,
                                            AuthErrors.message(this, e), Toast.LENGTH_LONG).show()))
                    .show();
        });
        findViewById(R.id.btnLogout).setOnClickListener(v -> {
            CloudSync.clearLocal(this);          // xóa dữ liệu trên máy (vẫn còn trên Firestore)
            FirebaseAuth.getInstance().signOut();
            Toast.makeText(this, R.string.logout_done, Toast.LENGTH_SHORT).show();
            Intent i = new Intent(this, LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            finish();
        });
    }

    private void bindAccount() {
        tvAccountName.setText(UserUtils.displayName(user));
        String email = user.getEmail();
        tvAccountEmail.setText(email == null ? "" : email);
    }

    private void showChangeNameDialog() {
        TextInputLayout til = new TextInputLayout(this);
        til.setHint(getString(R.string.set_name_hint));
        TextInputEditText input = new TextInputEditText(til.getContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setSingleLine(true);
        input.setText(UserUtils.displayName(user));
        til.addView(input);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(til);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_change_name)
                .setView(box)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.set_save, (d, w) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.set_name_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    UserProfileChangeRequest req = new UserProfileChangeRequest.Builder()
                            .setDisplayName(name).build();
                    user.updateProfile(req)
                            .addOnSuccessListener(x -> {
                                bindAccount();
                                Toast.makeText(this, R.string.set_name_saved, Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> Toast.makeText(this,
                                    AuthErrors.message(this, e), Toast.LENGTH_LONG).show());
                })
                .show();
    }

    // ---------------------------------------------------------------- Phiên bản

    private void showVersion() {
        String version = "";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = info.versionName == null ? "" : info.versionName;
        } catch (Exception ignored) {
            // không đọc được thì để trống
        }
        TextView tv = findViewById(R.id.tvVersion);
        tv.setText(getString(R.string.set_version, version));
        tv.setVisibility(version.isEmpty() ? View.GONE : View.VISIBLE);
    }
}