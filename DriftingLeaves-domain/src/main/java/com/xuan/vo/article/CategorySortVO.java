package com.xuan.vo.article;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * <p>
 * 分类排序视图类 - 返回手动排序所需的分类ID、名称和当前排序值。
 * </p>
 */
@Data
public class CategorySortVO {

    /**
     * 分类ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    /**
     * 分类名称
     */
    private String label;

    /**
     * 当前排序值
     */
    private Integer sortOrder;
}
