package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogArticleContent;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章正文 Mapper。
 */
@Mapper
public interface ArticleContentMapper extends BaseMapper<BlogArticleContent> {
}
