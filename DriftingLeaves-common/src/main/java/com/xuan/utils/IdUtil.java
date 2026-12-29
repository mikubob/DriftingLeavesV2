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
     * 批量写入前拒绝空集合，避免生成无目标的更新或删除条件。
     *
     * @param ids 本次操作的主键列表
     */
    public static void requireIds(List<Long> ids) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
    }

    /**
     * 完整排序必须覆盖当前范围内的全部主键，每项恰好一次。
     *
     * @param ids 按目标顺序提交的主键
     * @param currentIds 数据库中同一范围内的唯一主键
     * @return 非空且没有重复、遗漏或多余项时返回 true
     */
    public static boolean isCompleteOrder(List<Long> ids, List<Long> currentIds) {
        return !ids.isEmpty() && ids.size() == currentIds.size() && new HashSet<>(ids).containsAll(currentIds);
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
