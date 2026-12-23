package com.xuan.utils;

/**
 * 模糊查询工具类 - 按 MySQL 默认的 LIKE 转义规则处理查询关键词。
 */
public final class LikeUtils {

    private LikeUtils() {
    }

    /**
     * 转义关键词中的特殊字符，两侧的通配符由 MyBatis-Plus 自动添加。
     *
     * @param keyword 查询关键词
     * @return 转义后的关键词，未传入时返回 null
     */
    public static String escape(String keyword) {
        if (keyword == null) {
            return null;
        }
        // 先处理反斜杠，避免重复转义后续添加的转义符。
        return keyword.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
