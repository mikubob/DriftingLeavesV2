package xyz.xuan.pojo.vo.blog;

import lombok.Data;

/**
 * 上下篇及相关文章链接
 */
@Data
public class ArticleLinkVO {

    // 文章 ID
    private Long id;

    // 文章标题
    private String title;

    // 文章别名
    private String slug;
}
