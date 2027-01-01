package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 文章编辑页的分类或标签选项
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
