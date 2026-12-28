package com.xuan.utils;

import java.util.HashSet;
import java.util.List;

/**
 * 接口十进制主键的格式、范围和列表去重校验。
 */
public final class IdUtil {

    /** 正整数 ID 的十进制写法，数值上限由解析或校验注解检查。 */
    public static final String REGEXP = "[1-9][0-9]{0,18}";

    private IdUtil() {
    }

    /**
     * 按原顺序读取 ID。排序至少要有一项，清空授权却要用空数组，所以数量交给各自的表单检查。
     *
     * @param ids 原始 ID 字符串列表
     * @return 按提交顺序排列的主键
     */
    public static List<Long> parseIds(List<String> ids) {
        if (ids == null || new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("ID 不能为空或重复");
        }
        return ids.stream().map(IdUtil::parseId).toList();
    }

    /**
     * 按十进制正整数读取 ID，拒绝空值、前导零和超出 Long 范围的值。
     *
     * @param id 接口提交的 ID 字符串
     * @return 用于查询的主键
     */
    public static Long parseId(String id) {
        if (id == null || !id.matches(REGEXP)) {
            throw new IllegalArgumentException("请提交正整数 ID 字符串");
        }
        return Long.valueOf(id);
    }
}
