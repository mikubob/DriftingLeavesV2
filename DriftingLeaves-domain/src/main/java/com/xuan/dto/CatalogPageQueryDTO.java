package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按 ID、关键词和展示状态分页查询。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CatalogPageQueryDTO extends KeywordPageQueryDTO {

    /**
     * 精确匹配的记录 ID
     */
    private Long id;

    /**
     * 展示状态，0 隐藏，1 展示
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
