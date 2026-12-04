package com.example.snaplearn.util;

import com.example.snaplearn.data.SavedWord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Ôn tập thông minh theo kiểu hộp Leitner (lặp lại ngắt quãng).
 *
 * <p>Mỗi từ nằm ở một "bậc" từ 0 đến 5. Trả lời đúng thì lên một bậc và lần ôn sau cách xa hơn;
 * trả lời sai thì về bậc 0 và sẽ được hỏi lại sớm. Nhờ vậy từ khó xuất hiện nhiều,
 * từ đã thuộc xuất hiện thưa dần.
 *
 * <pre>
 * bậc 1: ôn lại sau 1 ngày     bậc 4: sau 7 ngày
 * bậc 2: sau 2 ngày            bậc 5: sau 14 ngày (coi như đã thuộc)
 * bậc 3: sau 4 ngày            sai  : về bậc 0, hỏi lại sau 10 phút
 * </pre>
 *
 * Lớp này không phụ thuộc Android nên kiểm thử được bằng JUnit thường.
 */
public final class Review {

    public static final int MAX_BOX = 5;
    /** Từ ở bậc này trở lên được xem là đã thuộc. */
    public static final int LEARNED_BOX = 4;

    private static final long MINUTE = 60_000L;
    private static final long DAY = 24L * 60 * MINUTE;
    /** Khoảng chờ trước lần ôn kế tiếp, theo bậc mới (chỉ số 0 dùng cho câu trả lời sai). */
    private static final long[] INTERVALS = {
            10 * MINUTE, 1 * DAY, 2 * DAY, 4 * DAY, 7 * DAY, 14 * DAY
    };

    private Review() {}

    /** Từ đã đến hạn ôn tại thời điểm {@code now}. */
    public static boolean isDue(SavedWord w, long now) {
        return w.dueAt <= now;
    }

    public static boolean isLearned(SavedWord w) {
        return w.box >= LEARNED_BOX;
    }

    public static int countDue(List<SavedWord> words, long now) {
        int n = 0;
        for (SavedWord w : words) if (isDue(w, now)) n++;
        return n;
    }

    /** Cập nhật bậc và hạn ôn của từ sau một câu trả lời. */
    public static void apply(SavedWord w, boolean correct, long now) {
        if (correct) {
            w.box = Math.min(MAX_BOX, w.box + 1);
        } else {
            w.box = 0;
            w.wrongCount++;
        }
        w.dueAt = now + INTERVALS[w.box];
    }

    /**
     * Chọn tối đa {@code max} từ cho một lượt ôn: từ đến hạn trước (bậc thấp, tức từ yếu, lên đầu),
     * nếu chưa đủ thì lấy thêm từ sắp đến hạn nhất. Thứ tự bằng nhau được xáo ngẫu nhiên.
     */
    public static List<SavedWord> pick(List<SavedWord> all, int max, long now, Random random) {
        List<SavedWord> list = new ArrayList<>(all);
        Collections.shuffle(list, random);
        Collections.sort(list, (a, b) -> { // sort ổn định nên phần xáo ở trên vẫn là thứ tự phụ
            boolean da = isDue(a, now);
            boolean db = isDue(b, now);
            if (da != db) return da ? -1 : 1;
            if (da) return Integer.compare(a.box, b.box);
            return Long.compare(a.dueAt, b.dueAt);
        });
        List<SavedWord> out = new ArrayList<>(list.subList(0, Math.min(max, list.size())));
        Collections.shuffle(out, random); // đã chọn xong, trộn để từ đến hạn không luôn nằm đầu bài
        return out;
    }
}
