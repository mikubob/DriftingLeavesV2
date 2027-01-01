package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.blog.ArticleQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleReader;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.vo.blog.ArticleArchiveVO;
import xyz.xuan.pojo.vo.blog.ArticleCardVO;
import xyz.xuan.pojo.vo.blog.ArticleDetailVO;
import xyz.xuan.pojo.vo.blog.ArticleLinkVO;
import xyz.xuan.pojo.vo.blog.ArticleNavigationVO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 按博客阅读权限查询文章、归档和导航
 */
public interface ArticleReadMapper {

    /**
     * 按标题和可见分类、标签筛选文章
     *
     * @param page   分页参数
     * @param query  筛选条件
     * @param reader 阅读范围
     * @return 文章卡片分页结果
     */
    Page<ArticleCardVO> selectArticlePage(Page<ArticleCardVO> page, @Param("query") ArticleQueryDTO query,
                                          @Param("reader") ArticleReader reader);

    /**
     * 批量查询本页文章的可见标签、点赞数及本人点赞状态
     *
     * @param articleIds 已通过阅读校验的文章 ID
     * @param userId     博客用户 ID，匿名时为空
     * @return 按文章 ID 索引的关联资料
     */
    @MapKey("id")
    Map<Long, ArticleCardVO> selectArticleAssociations(@Param("articleIds") List<Long> articleIds,
                                                       @Param("userId") Long userId);

    /**
     * 仅为当前可读文章累加一次阅读量
     *
     * @param slug   文章别名
     * @param reader 阅读范围
     * @return 更新篇数
     */
    int incrementVisitCount(@Param("slug") String slug, @Param("reader") ArticleReader reader);

    /**
     * 读取文章详情和评论开关
     *
     * @param slug   文章别名
     * @param reader 阅读范围
     * @return 文章详情，不可读时为空
     */
    ArticleDetailVO selectArticleDetail(@Param("slug") String slug, @Param("reader") ArticleReader reader);

    /**
     * 以首次发布时间和 ID 定位相邻文章
     *
     * @param article  当前文章
     * @param reader   阅读范围
     * @param previous 是否查询较早一篇
     * @return 相邻文章，没有时为空
     */
    ArticleLinkVO selectAdjacentArticle(@Param("article") ArticleDetailVO article, @Param("reader") ArticleReader reader,
                                        @Param("previous") boolean previous);

    /**
     * 查询共享可见分类或标签的其他可读文章
     *
     * @param article 当前文章
     * @param reader  阅读范围
     * @return 相关文章
     */
    List<ArticleLinkVO> selectRelatedArticles(@Param("article") ArticleDetailVO article,
                                              @Param("reader") ArticleReader reader);

    /**
     * 查询可见分类和可读文章数
     *
     * @param reader 阅读范围
     * @return 分类导航
     */
    List<ArticleNavigationVO> selectCategoryNavigation(@Param("reader") ArticleReader reader);

    /**
     * 查询可见标签和可读文章数
     *
     * @param reader 阅读范围
     * @return 标签导航
     */
    List<ArticleNavigationVO> selectTagNavigation(@Param("reader") ArticleReader reader);

    /**
     * 按首次发布时间分页查询归档
     *
     * @param page   分页参数
     * @param reader 阅读范围
     * @param start  月初，空表示不限月份
     * @param end    月末最后一秒
     * @return 归档分页结果
     */
    Page<ArticleArchiveVO> selectArchivePage(Page<ArticleArchiveVO> page, @Param("reader") ArticleReader reader,
                                             @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 查询可读文章的互动资料
     *
     * @param articleId 文章 ID
     * @param reader    阅读范围
     * @return 文章资料，不可读时为空
     */
    Article selectReadableArticle(@Param("articleId") Long articleId, @Param("reader") ArticleReader reader);
}
