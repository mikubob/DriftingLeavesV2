package com.xuan.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 批量操作参数类，校验本次操作的目标 ID，每次最多选择 100 项。
 */
public class BatchIdsDTO extends IdListDTO {

    /**
     * 查询参数与 JSON 表单共用的批量操作上限，完整排序不受此限制。
     */
    public static final int MAX_IDS = 100;

    /**
     * 获取本次批量操作的目标。
     *
     * @return 最多 100 个目标 ID
     */
    @Override
    @Size(max = MAX_IDS)
    public List<Long> getIds() {
        return super.getIds();
    }
}
