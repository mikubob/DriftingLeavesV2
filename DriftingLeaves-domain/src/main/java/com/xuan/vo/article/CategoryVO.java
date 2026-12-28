package com.xuan.vo.article;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台分类资料，分类管理和文章回显共用同一组字段。
 */
@Data
public class CategoryVO {

    /**
     * 分类 ID
     */
    private Long categoryId;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 分类访问别名
     */
    private String slug;

    /**
     * 分类说明，未填写时为空
     */
    private String description;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 分类展示状态，0 隐藏，1 展示
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最近一次修改时间
     */
    private LocalDateTime updateTime;
}
