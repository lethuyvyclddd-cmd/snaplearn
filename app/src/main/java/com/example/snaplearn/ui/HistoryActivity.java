package com.example.snaplearn.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.CloudSync;
import com.example.snaplearn.data.HistoryDao;
import com.example.snaplearn.data.HistoryItem;
import com.example.snaplearn.R;
import com.example.snaplearn.data.SavedWord;
import com.example.snaplearn.data.SavedWordDao;
import com.example.snaplearn.data.VocabRepository;
import com.example.snaplearn.util.Speaker;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Lịch sử các lần nhận dạng gần đây. */
public class HistoryActivity extends AppCompatActivity {

    private RecyclerView recycler;
    private View layoutEmpty;          // khối "trống" (biểu tượng + dòng chữ)
    private TextView tvCount;          // "N lần nhận dạng gần đây"
    private Button btnClearAll;
    private HistoryAdapter adapter;
    private Speaker speaker;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        recycler = findViewById(R.id.recycler);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvCount = findViewById(R.id.tvCount);
        btnClearAll = findViewById(R.id.btnClearAll);
        speaker = Speaker.getInstance(this);

        adapter = new HistoryAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        btnClearAll.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.dlg_clear_title)
                .setMessage(R.string.dlg_clear_message)
                .setPositiveButton(R.string.btn_delete, (d, which) -> clearAll())
                .setNegativeButton(R.string.btn_cancel, null)
                .show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppDatabase.IO.execute(() -> {
            List<HistoryItem> list = AppDatabase.get(this).historyDao().getAll();
            Set<String> saved = new HashSet<>();
            for (SavedWord w : AppDatabase.get(this).savedWordDao().getAll()) saved.add(w.en);
            runOnUiThread(() -> {
                adapter.setSavedWords(saved);
                adapter.setItems(list);
                updateEmpty();
            });
        });
    }

    private void clearAll() {
        AppDatabase.IO.execute(() -> {
            HistoryDao dao = AppDatabase.get(this).historyDao();
            List<HistoryItem> all = dao.getAll();
            for (HistoryItem h : all) {
                if (h.imagePath != null) new File(h.imagePath).delete();
            }
            CloudSync.deleteHistories(all); // đồng bộ Firestore
            dao.clear();
            runOnUiThread(() -> {
                adapter.setItems(new ArrayList<>());
                updateEmpty();
            });
        });
    }

    /** Cập nhật trạng thái trống, số lượng và nút "Xóa tất cả". */
    private void updateEmpty() {
        int count = adapter.getItemCount();
        boolean empty = count == 0;
        layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        btnClearAll.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvCount.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (!empty) tvCount.setText(getString(R.string.history_count, count));
    }

    // ---------------------------------------------------------------- Lưu vào sổ

    private VocabRepository vocab, cocoVocab;

    /** Lấy câu ví dụ theo khóa từ (bản lịch sử không lưu câu ví dụ). Gọi trên luồng IO. */
    private String findExample(int key) {
        try {
            if (key >= 10000) {
                if (cocoVocab == null) cocoVocab = new VocabRepository(this, "coco_vocab.json", 10000);
                VocabRepository.Entry e = cocoVocab.findByIndex(key - 10000);
                return e == null ? "" : e.example;
            }
            if (vocab == null) vocab = new VocabRepository(this, "vocab.json", 0);
            VocabRepository.Entry e = vocab.findByIndex(key);
            return e == null ? "" : e.example;
        } catch (Exception e) {
            return "";
        }
    }

    /** Sao chép ảnh sang file riêng để xóa lịch sử không làm mất ảnh trong sổ (và ngược lại). */
    private String copyThumb(HistoryItem item) {
        if (item.imagePath == null) return null;
        File src = new File(item.imagePath);
        if (!src.exists()) return null;
        try {
            File dir = new File(getFilesDir(), "thumbs");
            if (!dir.exists()) dir.mkdirs();
            File dst = new File(dir, item.vocabKey + "_" + System.currentTimeMillis() + ".jpg");
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return dst.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private void saveToNotebook(HistoryItem item, Button btn) {
        btn.setEnabled(false);
        AppDatabase.IO.execute(() -> {
            try {
                SavedWordDao dao = AppDatabase.get(this).savedWordDao();
                if (dao.countByEn(item.en) == 0) {
                    SavedWord w = new SavedWord();
                    w.vocabIndex = item.vocabKey;
                    w.en = item.en;
                    w.vi = item.vi;
                    w.phonetic = item.phonetic;
                    w.example = findExample(item.vocabKey);
                    w.imagePath = copyThumb(item);
                    w.savedAt = System.currentTimeMillis();
                    long rowId = dao.insert(w);
                    if (rowId == -1 && w.imagePath != null) new File(w.imagePath).delete(); // trùng khóa
                    else CloudSync.pushWord(w); // đồng bộ Firestore
                    if (rowId != -1) {
                        runOnUiThread(() ->
                                Toast.makeText(this, R.string.msg_saved, Toast.LENGTH_SHORT).show());
                    }
                }
                runOnUiThread(() -> {
                    adapter.markSaved(item.en);
                    btn.setText(R.string.btn_saved);
                    btn.setEnabled(false);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, getString(R.string.msg_save_error, e.getMessage()),
                            Toast.LENGTH_LONG).show();
                    btn.setEnabled(true);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private static class HistoryViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivThumb;
        final TextView tvEn, tvPhonetic, tvVi, tvMeta, tvConfidence;
        final Button btnSpeak, btnDelete, btnSave;

        HistoryViewHolder(@NonNull View v) {
            super(v);
            ivThumb = v.findViewById(R.id.ivThumb);
            tvEn = v.findViewById(R.id.tvEn);
            tvPhonetic = v.findViewById(R.id.tvPhonetic);
            tvVi = v.findViewById(R.id.tvVi);
            tvMeta = v.findViewById(R.id.tvMeta);
            tvConfidence = v.findViewById(R.id.tvConfidence);
            btnSpeak = v.findViewById(R.id.btnSpeak);
            btnDelete = v.findViewById(R.id.btnDelete);
            btnSave = v.findViewById(R.id.btnSave);
        }
    }

    private class HistoryAdapter extends RecyclerView.Adapter<HistoryViewHolder> {
        private final List<HistoryItem> items = new ArrayList<>();
        private final Set<String> savedWords = new HashSet<>();

        void setSavedWords(Set<String> s) {
            savedWords.clear();
            savedWords.addAll(s);
        }

        void markSaved(String en) {
            savedWords.add(en);
        }

        void setItems(List<HistoryItem> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_history, parent, false);
            return new HistoryViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull HistoryViewHolder h, int position) {
            HistoryItem item = items.get(position);
            h.tvEn.setText(item.en);
            h.tvVi.setText(item.vi);
            boolean hasPhonetic = item.phonetic != null && !item.phonetic.isEmpty();
            h.tvPhonetic.setText(hasPhonetic ? item.phonetic : "");
            h.tvPhonetic.setVisibility(hasPhonetic ? View.VISIBLE : View.GONE);
            // Độ tin cậy hiện ở nhãn riêng, thời gian ở dòng bên cạnh
            h.tvConfidence.setText(getString(R.string.res_confidence, Math.round(item.confidence * 100)));
            h.tvMeta.setText(timeFormat.format(new Date(item.time)));

            Bitmap thumb = null;
            if (item.imagePath != null && new File(item.imagePath).exists()) {
                thumb = BitmapFactory.decodeFile(item.imagePath);
            }
            h.ivThumb.setImageBitmap(thumb);

            h.btnSpeak.setOnClickListener(v -> {
                if (!speaker.speak(item.en)) {
                    Toast.makeText(HistoryActivity.this, R.string.msg_no_tts, Toast.LENGTH_SHORT).show();
                }
            });
            boolean saved = savedWords.contains(item.en);
            h.btnSave.setText(saved ? R.string.btn_saved : R.string.btn_save);
            h.btnSave.setEnabled(!saved);
            h.btnSave.setOnClickListener(v -> saveToNotebook(item, h.btnSave));

            h.btnDelete.setOnClickListener(v -> new AlertDialog.Builder(HistoryActivity.this)
                    .setTitle(R.string.dlg_delete_item_title)
                    .setMessage(getString(R.string.dlg_delete_item_message, item.en))
                    .setPositiveButton(R.string.btn_delete, (d, which) -> {
                        int pos = h.getBindingAdapterPosition();
                        if (pos == RecyclerView.NO_POSITION) return;
                        HistoryItem removed = items.remove(pos);
                        notifyItemRemoved(pos);
                        updateEmpty();
                        AppDatabase.IO.execute(() -> {
                            AppDatabase.get(HistoryActivity.this).historyDao().delete(removed);
                            CloudSync.deleteHistory(removed); // đồng bộ Firestore
                            if (removed.imagePath != null) new File(removed.imagePath).delete();
                        });
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show());
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}