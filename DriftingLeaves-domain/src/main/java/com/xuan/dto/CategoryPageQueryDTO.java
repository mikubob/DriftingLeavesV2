package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按关键词和展示状态分页查询后台分类。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryPageQueryDTO extends KeywordPageQueryDTO {

    /**
     * 分类状态，0隐藏、1展示，不传时查询全部状态
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
