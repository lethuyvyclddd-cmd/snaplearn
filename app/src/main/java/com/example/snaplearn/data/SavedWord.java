package com.example.snaplearn.data;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Một từ đã lưu vào sổ từ vựng. */
@Entity(tableName = "saved_words", indices = {@Index(value = {"vocabIndex"}, unique = true)})
public class SavedWord {
    @PrimaryKey(autoGenerate = true)
    public long id;
    public int vocabIndex;
    public String en;
    public String vi;
    public String phonetic;
    public String example;
    public String imagePath;
    public long savedAt;

    // ---- Ôn tập thông minh (lặp lại ngắt quãng, xem util/Review.java)
    /** Bậc ghi nhớ 0..5: càng cao càng thuộc, khoảng cách giữa các lần ôn càng dài. */
    @ColumnInfo(defaultValue = "0")
    public int box;
    /** Thời điểm (ms) từ này cần được ôn lại. 0 = chưa ôn bao giờ, đến hạn ngay. */
    @ColumnInfo(defaultValue = "0")
    public long dueAt;
    /** Tổng số lần trả lời sai. */
    @ColumnInfo(defaultValue = "0")
    public int wrongCount;
}
