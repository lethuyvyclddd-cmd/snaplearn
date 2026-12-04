package com.example.snaplearn.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.snaplearn.data.SavedWord;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ReviewTest {

    private static final long NOW = 1_000_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long DAY = 24 * 60 * MIN;

    private static SavedWord word(String en, int box, long dueAt) {
        SavedWord w = new SavedWord();
        w.en = en;
        w.box = box;
        w.dueAt = dueAt;
        return w;
    }

    @Test
    public void newWordIsDueImmediately() {
        assertTrue(Review.isDue(word("cat", 0, 0), NOW));
    }

    @Test
    public void correctAnswersClimbBoxesWithGrowingIntervals() {
        SavedWord w = word("cat", 0, 0);
        long[] expectedDays = {1, 2, 4, 7, 14, 14}; // bậc 6 bị chặn ở 5
        int[] expectedBox = {1, 2, 3, 4, 5, 5};
        for (int i = 0; i < expectedDays.length; i++) {
            Review.apply(w, true, NOW);
            assertEquals(expectedBox[i], w.box);
            assertEquals(NOW + expectedDays[i] * DAY, w.dueAt);
        }
        assertEquals(0, w.wrongCount);
    }

    @Test
    public void wrongAnswerResetsBoxAndComesBackInTenMinutes() {
        SavedWord w = word("cat", 4, NOW + 7 * DAY);
        Review.apply(w, false, NOW);
        assertEquals(0, w.box);
        assertEquals(1, w.wrongCount);
        assertEquals(NOW + 10 * MIN, w.dueAt);
        assertFalse(Review.isDue(w, NOW));
        assertTrue(Review.isDue(w, NOW + 10 * MIN));
    }

    @Test
    public void learnedFromBoxFour() {
        assertFalse(Review.isLearned(word("a", 3, 0)));
        assertTrue(Review.isLearned(word("a", 4, 0)));
    }

    @Test
    public void countDueOnlyCountsDueWords() {
        List<SavedWord> list = new ArrayList<>();
        list.add(word("a", 0, 0));
        list.add(word("b", 2, NOW - 1));
        list.add(word("c", 3, NOW + DAY));
        assertEquals(2, Review.countDue(list, NOW));
    }

    @Test
    public void pickPutsDueWordsFirstWeakestFirst() {
        SavedWord strongDue = word("strongDue", 3, NOW - DAY);
        SavedWord weakDue = word("weakDue", 0, NOW - DAY);
        SavedWord midDue = word("midDue", 1, 0);
        SavedWord soon = word("soon", 2, NOW + 1 * DAY);
        SavedWord later = word("later", 5, NOW + 10 * DAY);
        List<SavedWord> all = new ArrayList<>();
        all.add(later);
        all.add(soon);
        all.add(strongDue);
        all.add(weakDue);
        all.add(midDue);

        // lấy 3 từ: đúng 3 từ đến hạn, không dính từ chưa đến hạn
        List<SavedWord> three = Review.pick(all, 3, NOW, new Random(1));
        assertEquals(3, three.size());
        assertTrue(three.contains(strongDue) && three.contains(weakDue) && three.contains(midDue));

        // lấy 4 từ: thêm từ sắp đến hạn nhất ("soon"), không phải "later"
        List<SavedWord> four = Review.pick(all, 4, NOW, new Random(2));
        assertEquals(4, four.size());
        assertTrue(four.contains(soon));
        assertFalse(four.contains(later));

        // khi chỉ lấy 2 từ, phải là hai từ yếu nhất trong nhóm đến hạn (bậc 0 và bậc 1)
        List<SavedWord> two = Review.pick(all, 2, NOW, new Random(3));
        assertTrue(two.contains(weakDue) && two.contains(midDue));
    }

    @Test
    public void pickReturnsEverythingWhenFewerThanMaxAndKeepsInputIntact() {
        List<SavedWord> all = new ArrayList<>();
        all.add(word("a", 0, 0));
        all.add(word("b", 1, NOW + DAY));
        List<SavedWord> out = Review.pick(all, 10, NOW, new Random(5));
        assertEquals(2, out.size());
        assertEquals("a", all.get(0).en); // danh sách gốc không bị đổi thứ tự
        assertEquals("b", all.get(1).en);
    }
}
