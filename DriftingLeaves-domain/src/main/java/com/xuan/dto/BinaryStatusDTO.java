package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量启停参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BinaryStatusDTO extends BatchIdsDTO {

    /** 目标状态，0 停用、1 启用。 */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 设置目标状态。
     *
     * @param status 目标状态，0 停用、1 启用
     */
    public void setStatus(Object status) {
        if (!(status instanceof Integer value)) {
            throw new IllegalArgumentException("目标状态必须为整数");
        }
        this.status = value;
    }
}
