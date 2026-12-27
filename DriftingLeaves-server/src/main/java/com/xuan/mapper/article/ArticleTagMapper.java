package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogArticleTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章与标签关联 Mapper。
 */
@Mapper
public interface ArticleTagMapper extends BaseMapper<BlogArticleTag> {
}
