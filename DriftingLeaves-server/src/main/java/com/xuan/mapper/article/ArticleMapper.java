package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminArticleQueryDTO;
import com.xuan.dto.ArticleQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.article.ArticleRowVO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章 Mapper。
 */
@Mapper
public interface ArticleMapper extends BaseMapper<BlogArticle> {

    /**
     * 核对写入后的分类和原始标签关联，隐藏分类仍可用。
     *
     * @param articleIds 已按作者范围核准的非空文章 ID 列表
     * @param maxTags 每篇文章允许的标签数
     * @return 分类与标签均完整且未超限的文章数
     */
    int countValidArticleLinks(@Param("articleIds") List<Long> articleIds, @Param("maxTags") int maxTags);

    /**
     * 创建单表查询的公开条件，筛选规则与 XML 的 publicArticle 片段一致。
     *
     * @param now 本次请求的截止时刻
     * @return 可继续追加主键、别名或排序的查询条件
     */
    static LambdaQueryWrapper<BlogArticle> publicArticles(LocalDateTime now) {
        return new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getStatus, 1)
                .eq(BlogArticle::getVisibility, 1)
                .isNull(BlogArticle::getDeletedAt)
                .le(BlogArticle::getPublishTime, now);
    }

    /**
     * 分页读取公开文章，不加载正文或标签集合。
     *
     * @param page 分页参数
     * @param query 列表筛选条件
     * @param keyword 已转义并加通配符的关键词，无关键词时为空
     * @param monthStart 首次发布月的起点，未指定时为空
     * @param monthEnd 下月起点，未指定时为空
     * @param now 本次请求的公开截止时刻
     * @return 满足全部条件的公开文章，无匹配时为空列表
     */
    List<ArticleVO> selectPublicArticles(@Param("page") Page<ArticleVO> page,
                                         @Param("query") ArticleQueryDTO query,
                                         @Param("keyword") String keyword,
                                         @Param("monthStart") LocalDateTime monthStart,
                                         @Param("monthEnd") LocalDateTime monthEnd,
                                         @Param("now") LocalDateTime now);

    /**
     * 按别名读取公开文章及正文。
     *
     * @param slug 区分大小写的文章别名
     * @param now 本次请求的公开截止时刻
     * @return 文章详情，不存在或不可见时为空
     */
    PublicDetailVO selectPublicDetail(@Param("slug") String slug, @Param("now") LocalDateTime now);

    /**
     * 按详情查询的同一公开范围原子增加阅读量，不改变文章的最后编辑时间。
     *
     * @param slug 区分大小写的文章别名
     * @param now 本次请求的公开截止时刻
     * @return 成功时为 1，文章不存在或不可见时为 0
     */
    int incrementPublicArticleViewCount(@Param("slug") String slug, @Param("now") LocalDateTime now);

    /**
     * 按导航顺序统计展示分类下的公开文章。
     *
     * @param now 公开截止时刻
     * @return 包含零篇分类的导航列表
     */
    List<NavigationVO.Category> selectPublicCategories(@Param("now") LocalDateTime now);

    /**
     * 按标签 ID 升序统计公开文章。
     *
     * @param now 公开截止时刻
     * @return 包含零篇标签的导航列表
     */
    List<NavigationVO.Tag> selectPublicTags(@Param("now") LocalDateTime now);

    /**
     * 分页查询后台文章或回收站。
     *
     * @param page 分页参数
     * @param query 列表条件
     * @param authorId 本人范围的账号 ID，全部范围为空
     * @param keyword 已转义并添加通配符的关键词
     * @return 含作者、分类和点赞数的文章
     */
    List<ArticleRowVO> selectArticleRows(@Param("page") Page<ArticleRowVO> page,
                                         @Param("query") AdminArticleQueryDTO query,
                                         @Param("authorId") Long authorId,
                                         @Param("keyword") String keyword);

    /**
     * 按操作范围读取单篇文章及正文，允许查看回收站。
     *
     * @param articleId 文章 ID
     * @param authorId 限定作者，全站范围为空
     * @return 文章详情，缺失或超出范围时为空
     */
    ArticleDetailVO selectArticleDetail(@Param("articleId") Long articleId, @Param("authorId") Long authorId);
}
