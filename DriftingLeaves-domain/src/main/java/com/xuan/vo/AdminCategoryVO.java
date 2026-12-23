package com.xuan.vo;

import com.xuan.entity.BlogCategory;

import java.time.LocalDateTime;

/**
 * 后台分类详情。
 */
public record AdminCategoryVO(String categoryId, String categoryName, String slug, String description,
                              Integer sortOrder, Integer status, LocalDateTime createTime, LocalDateTime updateTime) {

    /**
     * 将分类实体转换为后台分类详情。
     *
     * @param category 分类实体
     * @return 后台分类详情
     */
    public static AdminCategoryVO from(BlogCategory category) {
        return new AdminCategoryVO(category.getCategoryId().toString(), category.getCategoryName(),
                category.getSlug(), category.getDescription(), category.getSortOrder(), category.getStatus(),
                category.getCreateTime(), category.getUpdateTime());
    }
}
