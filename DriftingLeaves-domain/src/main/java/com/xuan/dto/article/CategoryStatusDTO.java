package com.xuan.dto.article;

import com.xuan.dto.BatchIdsDTO;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量修改分类状态参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryStatusDTO extends BatchIdsDTO {

    /**
     * 目标状态，0 隐藏、1 展示。
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 设置目标状态。
     *
     * @param status 目标状态，0 隐藏、1 展示
     */
    public void setStatus(Object status) {
        if (!(status instanceof Integer value)) {
            throw new IllegalArgumentException("分类状态必须为整数");
        }
        this.status = value;
    }
}
