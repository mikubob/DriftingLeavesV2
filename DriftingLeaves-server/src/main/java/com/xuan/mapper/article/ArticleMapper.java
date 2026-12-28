package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.AdminArticleQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.vo.article.ArticleRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章 Mapper。
 */
@Mapper
public interface ArticleMapper extends BaseMapper<BlogArticle> {

    /**
     * 查询后台列表或指定文章，读取单篇时允许查看回收站。
     *
     * @param page 分页参数，单篇时为空
     * @param adminArticleQueryDTO 列表条件，单篇时为空
     * @param authorId 本人范围的账号 ID，全部范围为空
     * @param articleId 单篇文章 ID，列表时为空
     * @param keyword 已转义并添加通配符的关键词
     * @return 含作者、分类和点赞数的文章
     */
    List<ArticleRowVO> selectArticleRows(Page<ArticleRowVO> page,
                                         @Param("adminArticleQueryDTO") AdminArticleQueryDTO adminArticleQueryDTO,
                                         @Param("authorId") Long authorId,
                                         @Param("articleId") Long articleId,
                                         @Param("keyword") String keyword);
}
