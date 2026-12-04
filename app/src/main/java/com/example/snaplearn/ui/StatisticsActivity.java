package com.example.snaplearn.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.snaplearn.R;
import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.HistoryDao;
import com.example.snaplearn.data.SavedWordDao;
import com.example.snaplearn.data.WordCount;
import com.example.snaplearn.util.Prefs;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Trang thống kê học tập. Mọi số liệu lấy từ cơ sở dữ liệu Room trên máy
 * (bảng saved_words và history) và SharedPreferences (ngày làm Quiz) nên xem được cả khi không có mạng.
 * Lưu ý: lịch sử chỉ giữ tối đa 100 lần nhận dạng gần nhất nên các số liệu
 * về nhận dạng được tính trên 100 lần đó.
 */
public class StatisticsActivity extends AppCompatActivity {

    private static final int TOP_LIMIT = 5;
    private static final int DAYS = 7;
    /** Ngưỡng độ tin cậy: trùng với quy tắc 0,40 ở màn hình Chụp ảnh. */
    private static final float MID = 0.4f;
    private static final float HIGH = 0.7f;

    private View layoutEmpty;
    private View scrollContent;
    private TextView tvWords, tvScans, tvAvg, tvStreak, tvWeekWords;
    private BarChartView chart;
    private TextView tvHigh, tvMid, tvLow;
    private LinearProgressIndicator pbHigh, pbMid, pbLow;
    private View sectionTop;
    private LinearLayout layoutTop;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_statistics);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        layoutEmpty = findViewById(R.id.layoutEmpty);
        scrollContent = findViewById(R.id.scrollContent);
        tvWords = findViewById(R.id.tvStatWords);
        tvScans = findViewById(R.id.tvStatScans);
        tvAvg = findViewById(R.id.tvStatAvg);
        tvStreak = findViewById(R.id.tvStatStreak);
        tvWeekWords = findViewById(R.id.tvWeekWords);
        chart = findViewById(R.id.chartWeek);
        tvHigh = findViewById(R.id.tvConfHigh);
        tvMid = findViewById(R.id.tvConfMid);
        tvLow = findViewById(R.id.tvConfLow);
        pbHigh = findViewById(R.id.pbConfHigh);
        pbMid = findViewById(R.id.pbConfMid);
        pbLow = findViewById(R.id.pbConfLow);
        sectionTop = findViewById(R.id.sectionTop);
        layoutTop = findViewById(R.id.layoutTop);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    /** Đọc số liệu ở luồng nền rồi cập nhật giao diện. */
    private void load() {
        AppDatabase.IO.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            HistoryDao hd = db.historyDao();
            SavedWordDao sd = db.savedWordDao();

            final int words = sd.count();
            final int scans = hd.count();
            Float avgBoxed = hd.avgConfidence();
            final float avg = avgBoxed == null ? 0f : avgBoxed;
            final int high = hd.countBetween(HIGH, 1.01f);
            final int mid = hd.countBetween(MID, HIGH);
            final int low = hd.countBetween(0f, MID);
            final List<WordCount> top = hd.topWords(TOP_LIMIT);
            List<Long> scanTimes = hd.getAllTimes();
            List<Long> saveTimes = sd.getAllSavedAt();

            long today = dayOf(System.currentTimeMillis());

            // Số lần nhận dạng trong 7 ngày gần nhất (cột cuối là hôm nay)
            final int[] perDay = new int[DAYS];
            for (Long t : scanTimes) {
                long diff = today - dayOf(t);
                if (diff >= 0 && diff < DAYS) perDay[DAYS - 1 - (int) diff]++;
            }

            // Số từ lưu trong 7 ngày gần nhất
            int savedWeekTmp = 0;
            for (Long t : saveTimes) {
                long diff = today - dayOf(t);
                if (diff >= 0 && diff < DAYS) savedWeekTmp++;
            }
            final int savedWeek = savedWeekTmp;

            // Chuỗi ngày học liên tiếp: ngày có nhận dạng hoặc có lưu từ.
            // Hôm nay chưa học thì vẫn tính chuỗi đến hôm qua.
            Set<Long> active = new HashSet<>();
            for (Long t : scanTimes) active.add(dayOf(t));
            for (Long t : saveTimes) active.add(dayOf(t));
            active.addAll(Prefs.getStudyDays(this));      // ngày làm Quiz
            int streakTmp = 0;
            long d = active.contains(today) ? today : today - 1;
            while (active.contains(d)) {
                streakTmp++;
                d--;
            }
            final int streak = streakTmp;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                bind(words, scans, avg, streak, savedWeek, perDay, high, mid, low, top);
            });
        });
    }

    private void bind(int words, int scans, float avg, int streak, int savedWeek,
                      int[] perDay, int high, int mid, int low, List<WordCount> top) {
        boolean empty = words == 0 && scans == 0;
        layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        scrollContent.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        // Bốn thẻ tổng quan
        tvWords.setText(String.valueOf(words));
        tvScans.setText(String.valueOf(scans));
        tvAvg.setText(scans == 0 ? getString(R.string.stat_none)
                : getString(R.string.stat_percent, Math.round(avg * 100)));
        tvStreak.setText(getString(R.string.stat_streak_value, streak));
        tvWeekWords.setText(getString(R.string.stat_week_words, savedWeek));

        // Biểu đồ 7 ngày
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM", Locale.getDefault());
        String[] labels = new String[DAYS];
        for (int i = 0; i < DAYS; i++) {
            if (i == DAYS - 1) {
                labels[i] = getString(R.string.stat_today);
            } else {
                Calendar c = Calendar.getInstance();          // lùi theo lịch, không lệch khi đổi giờ
                c.add(Calendar.DAY_OF_YEAR, -(DAYS - 1 - i));
                labels[i] = fmt.format(c.getTime());
            }
        }
        chart.setData(labels, perDay);

        // Phân bố độ tin cậy
        setConfidenceRow(tvHigh, pbHigh, getString(R.string.stat_conf_high, Math.round(HIGH * 100)), high, scans);
        setConfidenceRow(tvMid, pbMid, getString(R.string.stat_conf_mid,
                Math.round(MID * 100), Math.round(HIGH * 100) - 1), mid, scans);
        setConfidenceRow(tvLow, pbLow, getString(R.string.stat_conf_low, Math.round(MID * 100)), low, scans);

        // Từ nhận dạng nhiều nhất
        layoutTop.removeAllViews();
        sectionTop.setVisibility(top.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(this);
        int rank = 1;
        for (WordCount w : top) {
            View row = inflater.inflate(R.layout.item_stat_top, layoutTop, false);
            ((TextView) row.findViewById(R.id.tvRank)).setText(String.valueOf(rank++));
            ((TextView) row.findViewById(R.id.tvTopEn)).setText(w.en);
            ((TextView) row.findViewById(R.id.tvTopVi)).setText(w.vi);
            ((TextView) row.findViewById(R.id.tvTopCount)).setText(getString(R.string.stat_times, w.cnt));
            layoutTop.addView(row);
        }
    }

    private void setConfidenceRow(TextView label, LinearProgressIndicator bar,
                                  String name, int count, int total) {
        int pct = total == 0 ? 0 : Math.round(100f * count / total);
        label.setText(getString(R.string.stat_conf_row, name, count, pct));
        bar.setProgress(pct);
    }

    /** Số thứ tự ngày (theo múi giờ của máy) của một thời điểm. */
    private static long dayOf(long timeMillis) {
        return Prefs.dayOf(timeMillis);
    }
}