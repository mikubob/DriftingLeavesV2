package com.xuan.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.HashSet;
import java.util.List;

/**
 * 按提交顺序保存 ID，完整排序不限制条数。
 */
@Data
public class IdListDTO {

    /** 按提交顺序保存的目标 ID，至少一项且不能重复。 */
    @NotEmpty
    private List<Long> ids;

    /**
     * 校验 ID 的格式和唯一性，并转换为 Long 列表。
     *
     * @param ids 按提交顺序排列的 ID 字符串列表
     * @throws IllegalArgumentException 列表为 null、ID 重复或无法转换为有效的正整数主键
     */
    public void setIds(List<?> ids) {
        if (ids == null || new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("ID 不能为空或重复");
        }
        this.ids = ids.stream().map(id -> {
            if (!(id instanceof String value) || !value.matches("[1-9][0-9]{0,18}")) {
                throw new IllegalArgumentException("请提交正整数 ID 字符串");
            }
            return Long.valueOf(value);
        }).toList();
    }
}
