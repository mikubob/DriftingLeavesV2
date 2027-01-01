package xyz.xuan.server.service;

import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.blog.ArticleArchiveQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleQueryDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.vo.blog.ArticleArchiveVO;
import xyz.xuan.pojo.vo.blog.ArticleCardVO;
import xyz.xuan.pojo.vo.blog.ArticleDetailVO;
import xyz.xuan.pojo.vo.blog.ArticleNavigationVO;

import java.util.List;

/**
 * 博客文章阅读、归档与导航服务
 */
public interface ArticleReadService {

    /**
     * 分页查询当前读者可见的文章
     *
     * @param articleQueryDTO 筛选条件
     * @return 文章卡片分页结果
     */
    PageResult<ArticleCardVO> getArticlePage(ArticleQueryDTO articleQueryDTO);

    /**
     * 阅读文章并记录一次访问
     *
     * @param slug         文章别名
     * @param visitorKey   浏览器 UUID
     * @param referrerHost 来源主机名
     * @return 含本次阅读量的文章详情
     */
    ArticleDetailVO readArticle(String slug, String visitorKey, String referrerHost);

    /**
     * 查询博客分类导航
     *
     * @return 可见分类和可读文章数
     */
    List<ArticleNavigationVO> getCategoryNavigation();

    /**
     * 查询博客标签导航
     *
     * @return 可见标签和可读文章数
     */
    List<ArticleNavigationVO> getTagNavigation();

    /**
     * 查询可读文章归档
     *
     * @param articleArchiveQueryDTO 月份和分页条件
     * @return 归档分页结果
     */
    PageResult<ArticleArchiveVO> getArchivePage(ArticleArchiveQueryDTO articleArchiveQueryDTO);

    /**
     * 校验当前读者对互动目标的阅读权限
     *
     * @param articleId 文章 ID
     */
    void checkArticleReadable(Long articleId);

    /**
     * 按指定用户的阅读范围查询互动所需的文章资料
     *
     * @param articleId 文章 ID
     * @param userId    读者 ID，匿名时为空
     * @return 文章资料，不可读时为空
     */
    Article getReadableArticle(Long articleId, Long userId);
}
