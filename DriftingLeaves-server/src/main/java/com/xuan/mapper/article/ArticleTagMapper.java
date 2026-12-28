package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.vo.article.ArticleRowVO;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 文章与标签关联 Mapper。
 */
@Mapper
public interface ArticleTagMapper extends BaseMapper<BlogArticleTag> {

    /**
     * 按文章分组读取当前页的标签，避免标签数量影响文章分页。
     *
     * @param articleIds 当前页非空的文章 ID 列表
     * @return 以文章 ID 为键，只填充文章 ID 和标签列表，无标签的文章不在结果中
     */
    @MapKey("articleId")
    Map<Long, ArticleRowVO> selectTagsByArticleIds(@Param("articleIds") List<Long> articleIds);

    /**
     * 为同一篇文章一次写入标签关联。
     *
     * @param articleId 文章 ID
     * @param tagIds 非空且已核对的标签 ID
     */
    void insertArticleTags(@Param("articleId") Long articleId, @Param("tagIds") List<Long> tagIds);
}
