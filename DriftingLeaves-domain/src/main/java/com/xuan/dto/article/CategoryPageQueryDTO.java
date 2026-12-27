package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 分类查询参数类 - 按关键词和展示状态分页查询后台分类。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CategoryPageQueryDTO extends KeywordPageQueryDTO {

    /**
     * 分类状态，0隐藏、1展示，不传时查询全部状态
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
