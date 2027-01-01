package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 当前读者可见的文章详情
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleDetailVO extends ArticleCardVO {

    // 文章类型，1 原创，2 转载，3 翻译
    private Integer articleType;

    // 转载或翻译的原作者
    private String originalAuthor;

    // 转载或翻译的原文地址
    private String sourceUrl;

    // 全站和文章均允许评论时为 1，否则为 0
    private Integer allowComment;

    // 过滤后的 HTML 正文
    private String contentHtml;

    // 较早一篇，没有时为空
    private ArticleLinkVO previous;

    // 较晚一篇，没有时为空
    private ArticleLinkVO next;

    // 同分类或同标签的其他可读文章
    private List<ArticleLinkVO> related;
}
