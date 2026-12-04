package com.example.snaplearn.util;

import java.util.Calendar;

/** Tính giờ nhắc kế tiếp. Tách riêng, không phụ thuộc Android, để kiểm thử được. */
public final class ReminderTime {

    private ReminderTime() {}

    /**
     * Thời điểm (ms) gần nhất trong tương lai mà đồng hồ chỉ {@code hour}:{@code minute}:00.
     * Nếu giờ đó hôm nay đã qua (hoặc đúng lúc này) thì lấy ngày mai.
     * Dùng Calendar nên đúng cả khi ngày đó có đổi giờ mùa hè.
     */
    public static long next(int hour, int minute, long nowMillis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMillis);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= nowMillis) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }
}
