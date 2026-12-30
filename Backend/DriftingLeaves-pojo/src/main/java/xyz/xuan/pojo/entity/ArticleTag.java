package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文章与标签关联
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArticleTag {

    // 关联 ID
    private Long id;

    // 文章 ID
    private Long articleId;

    // 标签 ID
    private Long tagId;
}
