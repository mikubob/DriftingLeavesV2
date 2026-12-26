package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 后台分类分页查询参数。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CategoryPageQueryDTO extends KeywordPageQueryDTO {

    /**
     * 分类状态，0 隐藏、1 展示，不传时查询全部状态。
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
