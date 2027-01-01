package xyz.xuan.pojo.dto.blog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 服务端从博客会话和有效授权确定的文章阅读范围
 */
@Getter
@RequiredArgsConstructor
public class ArticleReader {

    // 博客用户 ID，匿名时为空
    private final Long userId;

    // 是否有权阅读其他作者的私密文章
    private final boolean canReadPrivate;
}
