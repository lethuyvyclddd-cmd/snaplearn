package com.example.snaplearn.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.CloudSync;
import com.example.snaplearn.R;
import com.example.snaplearn.data.SavedWord;
import com.example.snaplearn.util.Review;
import com.example.snaplearn.util.Speaker;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Màn hình sổ từ vựng: danh sách từ đã lưu, nghe phát âm, xóa. */
public class NotebookActivity extends AppCompatActivity {

    private RecyclerView recycler;
    private View layoutEmpty;          // khối "trống" (biểu tượng + dòng chữ)
    private TextView tvCount;          // "N từ đã lưu"
    private TextView tvEmpty;          // dòng chữ trong khối trống
    private View layoutSearch;         // ô tìm kiếm
    private String query = "";         // từ khóa đang tìm
    private WordAdapter adapter;
    private Speaker speaker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notebook);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        recycler = findViewById(R.id.recycler);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvCount = findViewById(R.id.tvCount);
        tvEmpty = findViewById(R.id.tvEmpty);
        layoutSearch = findViewById(R.id.layoutSearch);
        speaker = Speaker.getInstance(this);

        adapter = new WordAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        // Gõ đến đâu lọc đến đó
        ((TextView) findViewById(R.id.etSearch)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                adapter.applyFilter(query);
                updateEmpty();
            }
        });
    }

    /** Bỏ dấu, bỏ hoa thường để gõ "ca" vẫn tìm ra "cá", "con cá". */
    private static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D');
        return n.toLowerCase(Locale.ROOT).trim();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppDatabase.IO.execute(() -> {
            List<SavedWord> list = AppDatabase.get(this).savedWordDao().getAll();
            runOnUiThread(() -> {
                adapter.setItems(list);
                updateEmpty();
            });
        });
    }

    /** Cập nhật ô tìm kiếm, trạng thái trống và số từ. */
    private void updateEmpty() {
        int total = adapter.getTotalCount();
        int shown = adapter.getItemCount();
        boolean hasQuery = !query.trim().isEmpty();
        boolean empty = shown == 0;

        layoutSearch.setVisibility(total > 0 ? View.VISIBLE : View.GONE);
        layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvEmpty.setText(total == 0 ? R.string.msg_notebook_empty : R.string.msg_search_empty);
        tvCount.setVisibility(total > 0 ? View.VISIBLE : View.GONE);
        if (total > 0) {
            int due = adapter.getDueCount();
            tvCount.setText(hasQuery
                    ? getString(R.string.notebook_count_filtered, shown, total)
                    : due > 0 ? getString(R.string.notebook_count_due, total, due)
                    : getString(R.string.notebook_count, total));
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private static class WordViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivThumb;
        final TextView tvEn, tvVi, tvPhonetic;
        final Button btnSpeak, btnDelete;

        WordViewHolder(@NonNull View v) {
            super(v);
            ivThumb = v.findViewById(R.id.ivThumb);
            tvEn = v.findViewById(R.id.tvEn);
            tvVi = v.findViewById(R.id.tvVi);
            tvPhonetic = v.findViewById(R.id.tvPhonetic);
            btnSpeak = v.findViewById(R.id.btnSpeak);
            btnDelete = v.findViewById(R.id.btnDelete);
        }
    }

    private class WordAdapter extends RecyclerView.Adapter<WordViewHolder> {
        private final List<SavedWord> all = new ArrayList<>();    // toàn bộ từ trong sổ
        private final List<SavedWord> items = new ArrayList<>();  // các từ đang hiển thị (sau khi lọc)

        void setItems(List<SavedWord> list) {
            all.clear();
            all.addAll(list);
            applyFilter(query); // giữ nguyên từ khóa đang gõ khi quay lại màn hình
        }

        void applyFilter(String q) {
            String key = normalize(q);
            items.clear();
            for (SavedWord w : all) {
                if (key.isEmpty() || normalize(w.en).contains(key) || normalize(w.vi).contains(key)) {
                    items.add(w);
                }
            }
            notifyDataSetChanged();
        }

        int getTotalCount() {
            return all.size();
        }

        /** Số từ đã đến hạn ôn (theo ôn tập thông minh). */
        int getDueCount() {
            return Review.countDue(all, System.currentTimeMillis());
        }

        @NonNull
        @Override
        public WordViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_word, parent, false);
            return new WordViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull WordViewHolder h, int position) {
            SavedWord w = items.get(position);
            h.tvEn.setText(w.en);
            h.tvVi.setText(w.vi);
            // Phiên âm có thể rỗng: ẩn đi cho gọn
            if (w.phonetic == null || w.phonetic.isEmpty()) {
                h.tvPhonetic.setVisibility(View.GONE);
            } else {
                h.tvPhonetic.setText(w.phonetic);
                h.tvPhonetic.setVisibility(View.VISIBLE);
            }

            Bitmap thumb = null;
            if (w.imagePath != null && new File(w.imagePath).exists()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 4; // 512 -> 128px cho nhẹ
                thumb = BitmapFactory.decodeFile(w.imagePath, o);
            }
            h.ivThumb.setImageBitmap(thumb);

            h.btnSpeak.setOnClickListener(v -> {
                if (!speaker.speak(w.en)) {
                    Toast.makeText(NotebookActivity.this, R.string.msg_no_tts, Toast.LENGTH_SHORT).show();
                }
            });
            h.btnDelete.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                SavedWord removed = items.remove(pos);
                all.remove(removed);
                notifyItemRemoved(pos);
                updateEmpty();
                AppDatabase.IO.execute(() -> {
                    AppDatabase.get(NotebookActivity.this).savedWordDao().delete(removed);
                    CloudSync.deleteWord(removed); // đồng bộ Firestore
                    if (removed.imagePath != null) new File(removed.imagePath).delete();
                });
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}