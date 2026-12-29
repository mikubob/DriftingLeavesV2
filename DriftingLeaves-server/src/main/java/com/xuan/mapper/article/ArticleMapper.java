package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminArticleQueryDTO;
import com.xuan.dto.ArticleQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.vo.article.ArticleRowVO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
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
     * 分页和详情共用公开投影，不加载正文或标签集合。
     *
     * @param page 分页参数，按别名读取详情时为空
     * @param articleQueryDTO 列表筛选条件，详情时为空
     * @param slug 详情别名，分页时为空
     * @param keyword 已转义并加通配符的关键词，无关键词时为空
     * @param monthStart 首次发布月的起点，未指定时为空
     * @param monthEnd 下月起点，未指定时为空
     * @param now 本次请求的公开截止时刻
     * @return 满足全部条件的公开文章，无匹配时为空列表
     */
    List<ArticleVO> selectPublicArticles(@Param("page") Page<ArticleVO> page,
                                         @Param("articleQueryDTO") ArticleQueryDTO articleQueryDTO,
                                         @Param("slug") String slug,
                                         @Param("keyword") String keyword,
                                         @Param("monthStart") LocalDateTime monthStart,
                                         @Param("monthEnd") LocalDateTime monthEnd,
                                         @Param("now") LocalDateTime now);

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
     * 查询后台列表或指定文章，读取单篇时允许查看回收站。
     *
     * @param page 分页参数，单篇时为空
     * @param adminArticleQueryDTO 列表条件，单篇时为空
     * @param authorId 本人范围的账号 ID，全部范围为空
     * @param articleId 单篇文章 ID，列表时为空
     * @param keyword 已转义并添加通配符的关键词
     * @return 含作者、分类和点赞数的文章
     */
    List<ArticleRowVO> selectArticleRows(@Param("page") Page<ArticleRowVO> page,
                                         @Param("adminArticleQueryDTO") AdminArticleQueryDTO adminArticleQueryDTO,
                                         @Param("authorId") Long authorId,
                                         @Param("articleId") Long articleId,
                                         @Param("keyword") String keyword);
}
