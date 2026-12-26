package com.xuan.vo.article;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 后台分类手动排序列表项。
 */
@Data
public class CategorySortVO {

    /**
     * 分类 ID。
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    /**
     * 分类名称。
     */
    private String label;

    /**
     * 当前排序值。
     */
    private Integer sortOrder;
}
