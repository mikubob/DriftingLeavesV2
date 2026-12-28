package com.xuan.utils;

import java.util.Locale;

/**
 * 统一邮箱的比较与存储格式。
 */
public final class EmailUtil {

    private EmailUtil() {
    }

    /**
     * 去掉邮箱首尾空白，忽略大小写。
     *
     * @param email 原始邮箱
     * @return 归一化后的邮箱
     */
    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
