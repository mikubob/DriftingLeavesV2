package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogArticleLike;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章点赞 Mapper。
 */
@Mapper
public interface ArticleLikeMapper extends BaseMapper<BlogArticleLike> {
}
