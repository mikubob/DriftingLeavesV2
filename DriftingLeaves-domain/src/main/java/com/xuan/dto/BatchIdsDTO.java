package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * <p>
 * 批量操作参数类 - 校验本次操作的目标ID，每次最多选择100项。
 * </p>
 */
public class BatchIdsDTO extends IdListDTO {

    /**
     * 获取本次批量操作的目标。
     *
     * @return 最多 100 个目标 ID
     */
    @Override
    @Size(max = 100)
    public List<Long> getIds() {
        return super.getIds();
    }

    /**
     * 拒绝请求体中未声明的字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("批量操作不支持该字段");
    }
}
