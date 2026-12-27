package com.xuan.dto.article;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 新增分类参数类 - 在分类资料中补充初始展示状态。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryAddDTO extends CategoryDTO {

    /**
     * 初始状态，0隐藏、1展示
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status = 1;

    /**
     * 新增分类默认不填写说明，排序值为 0。
     */
    public CategoryAddDTO() {
        super(null);
        setSortOrder(0);
    }
}
