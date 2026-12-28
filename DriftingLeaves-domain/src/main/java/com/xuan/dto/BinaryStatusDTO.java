package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量启停或显隐参数，所有选中记录使用同一状态。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BinaryStatusDTO extends BatchIdsDTO {

    /**
     * 目标状态，0 停用或隐藏，1 启用或展示
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;
}
