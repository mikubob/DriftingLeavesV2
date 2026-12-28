package com.xuan.vo.article;

import lombok.Data;

/**
 * 返回手动排序所需的分类 ID、名称和当前排序值。
 */
@Data
public class CategorySortVO {

    /**
     * 分类 ID
     */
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
