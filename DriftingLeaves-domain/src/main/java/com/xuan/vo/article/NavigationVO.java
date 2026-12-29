package com.xuan.vo.article;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 博客导航，保留暂无公开文章的展示项。
 */
@Data
public class NavigationVO {

    /** 按排序值和 ID 升序排列的展示分类，无数据时为空列表。 */
    private final List<Category> categories;

    /** 按 ID 升序排列的全部标签，无数据时为空列表。 */
    private final List<Tag> tags;

    /** 导航中的展示分类。 */
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Category extends PublicCategoryVO {

        /** 该分类下的公开文章数。 */
        private Long articleCount;
    }

    /** 导航中的标签。 */
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Tag extends PublicTagVO {

        /** 使用该标签的公开文章数。 */
        private Long articleCount;
    }
}
