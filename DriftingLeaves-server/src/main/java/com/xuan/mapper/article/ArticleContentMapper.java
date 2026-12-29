package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogArticleContent;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章正文 Mapper。
 */
@Mapper
public interface ArticleContentMapper extends BaseMapper<BlogArticleContent> {

    /**
     * 附件预览只读取原文，不加载旧的 HTML 缓存。
     *
     * @param articleId 已通过访问范围检查的文章 ID
     * @return Markdown 原文，未保存正文时返回空串
     */
    default String selectMarkdown(Long articleId) {
        BlogArticleContent content = selectOne(new LambdaQueryWrapper<BlogArticleContent>()
                .select(BlogArticleContent::getMarkdownContent)
                .eq(BlogArticleContent::getArticleId, articleId));
        return content == null ? "" : content.getMarkdownContent();
    }
}
