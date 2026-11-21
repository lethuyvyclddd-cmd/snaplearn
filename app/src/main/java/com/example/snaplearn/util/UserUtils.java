package com.example.snaplearn.util;

import com.google.firebase.auth.FirebaseUser;

public final class UserUtils {

    private UserUtils() {}

    /** Tên hiển thị: ưu tiên tên đã đặt, không có thì dùng phần đầu email. */
    public static String displayName(FirebaseUser user) {
        String name = user.getDisplayName();
        if (name != null && !name.trim().isEmpty()) return name;
        String email = user.getEmail() == null ? "" : user.getEmail();
        return email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
    }
}