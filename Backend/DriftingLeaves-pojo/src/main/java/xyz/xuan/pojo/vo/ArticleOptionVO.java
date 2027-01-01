package xyz.xuan.pojo.vo;

import lombok.Data;

/**
 * 文章关联的分类或标签
 */
@Data
public class ArticleOptionVO {

    // 分类或标签 ID
    private Long id;

    // 显示名称
    private String name;

    // 网址别名
    private String slug;
}
