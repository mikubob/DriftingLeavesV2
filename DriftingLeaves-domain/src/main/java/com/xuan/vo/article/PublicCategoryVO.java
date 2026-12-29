package com.xuan.vo.article;

import lombok.Data;

/**
 * 文章所属的展示分类。
 */
@Data
public class PublicCategoryVO {

    /**
     * 分类 ID
     */
    private Long categoryId;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 区分大小写的分类别名
     */
    private String slug;

    /**
     * 分类说明，未填写时为空
     */
    private String description;

    /**
     * 展示顺序，值小的在前
     */
    private Integer sortOrder;
}
