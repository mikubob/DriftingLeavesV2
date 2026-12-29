package com.xuan.service.article;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminArticleQueryDTO;
import com.xuan.dto.ArticleFormDTO;
import com.xuan.dto.ArticleQueryDTO;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.article.ArticleRowVO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;

import java.util.List;

/**
 * 文章公开阅读、后台编辑与回收站管理。
 */
public interface IArticleService {

    /**
     * 分页查询文章或回收站，作者筛选不能扩大当前账号的查询范围。
     *
     * @param adminArticleQueryDTO 列表筛选条件
     * @return 当前页的文章摘要，不加载正文
     */
    Page<ArticleRowVO> pageArticles(AdminArticleQueryDTO adminArticleQueryDTO);

    /**
     * 查询本人或当前范围内的文章，允许只读查看回收站。
     *
     * @param articleId 文章 ID
     * @return 编辑器的完整文章
     */
    ArticleDetailVO getArticleById(Long articleId);

    /**
     * 新建草稿或直接发布，作者取当前账号。
     *
     * @param articleFormDTO 完整文章表单
     * @return 新文章和生成的 ID
     */
    ArticleDetailVO addArticle(ArticleFormDTO articleFormDTO);

    /**
     * 修改文章。编辑已发布文章或切换状态时还需发布权限。
     *
     * @param articleId 文章 ID
     * @param articleFormDTO 完整文章表单
     * @return 事务内回读的编辑结果
     */
    ArticleDetailVO updateArticle(Long articleId, ArticleFormDTO articleFormDTO);

    /**
     * 批量发布或下架，独立检查发布权，整批提交成功后才通知。
     *
     * @param articleIds 文章 ID 列表
     * @param status 1 发布，2 下架
     */
    void batchUpdateArticleStatus(List<Long> articleIds, Integer status);

    /**
     * 回收只写删除时间，原发布状态、别名和关联保持不变。
     *
     * @param articleIds 正常文章 ID 列表
     */
    void batchRecycleArticles(List<Long> articleIds);

    /**
     * 恢复后一律下架，保留曾经发布的时间。
     *
     * @param articleIds 回收站文章 ID 列表
     */
    void batchRestoreArticles(List<Long> articleIds);

    /**
     * 永久删除回收站文章，删除和永久删除权限都必须覆盖所选文章。
     *
     * @param articleIds 回收站文章 ID 列表
     */
    void batchPurgeArticles(List<Long> articleIds);

    /**
     * 按多维条件的交集分页检索公开文章，不增加阅读量。
     *
     * @param articleQueryDTO 已校验的分页和筛选条件
     * @return 公开文章页，筛选隐藏分类时为空页
     */
    IPage<ArticleVO> pagePublicArticles(ArticleQueryDTO articleQueryDTO);

    /**
     * 按别名读取详情和相邻文章。
     *
     * @param slug 区分大小写的文章别名
     * @param countView 仅实际 GET 阅读时为真，HEAD 探测为假
     * @return 公开详情，不存在或不可见时抛出 404 异常
     */
    PublicDetailVO getPublicArticle(String slug, boolean countView);

    /**
     * 读取分类、标签及其公开文章数。
     *
     * @return 包含零篇展示项的导航，无数据时两个列表均为空
     */
    NavigationVO getArticleNavigation();
}
