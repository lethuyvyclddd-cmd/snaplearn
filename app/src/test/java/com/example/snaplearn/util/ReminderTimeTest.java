package com.example.snaplearn.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class ReminderTimeTest {

    private static long at(int y, int mo, int d, int h, int mi, int s) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo, d, h, mi, s);
        return c.getTimeInMillis();
    }

    @Test
    public void laterTodayStaysToday() {
        long now = at(2026, Calendar.DECEMBER, 4, 9, 30, 15);
        assertEquals(at(2026, Calendar.DECEMBER, 4, 20, 0, 0), ReminderTime.next(20, 0, now));
    }

    @Test
    public void alreadyPassedGoesToTomorrow() {
        long now = at(2026, Calendar.DECEMBER, 4, 21, 0, 0);
        assertEquals(at(2026, Calendar.DECEMBER, 5, 20, 0, 0), ReminderTime.next(20, 0, now));
    }

    @Test
    public void exactlyNowGoesToTomorrow() {
        long now = at(2026, Calendar.DECEMBER, 4, 20, 0, 0);
        assertEquals(at(2026, Calendar.DECEMBER, 5, 20, 0, 0), ReminderTime.next(20, 0, now));
    }

    @Test
    public void rollsOverMonthAndYear() {
        long now = at(2026, Calendar.DECEMBER, 31, 23, 59, 0);
        assertEquals(at(2027, Calendar.JANUARY, 1, 7, 5, 0), ReminderTime.next(7, 5, now));
    }

    @Test
    public void resultIsAlwaysInTheFuture() {
        long now = System.currentTimeMillis();
        for (int h = 0; h < 24; h++) assertTrue(ReminderTime.next(h, 0, now) > now);
    }
}
