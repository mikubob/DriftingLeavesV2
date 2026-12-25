package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogArticle;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * 文章 Mapper。
 */
@Mapper
public interface ArticleMapper extends BaseMapper<BlogArticle> {

    /**
     * 按详情页别名查找当前可公开阅读的文章。
     *
     * @param slug 文章别名
     * @param now 数据库当前时间
     * @return 公开文章 ID
     */
    Long selectPublicId(@Param("slug") String slug, @Param("now") LocalDateTime now);
}
