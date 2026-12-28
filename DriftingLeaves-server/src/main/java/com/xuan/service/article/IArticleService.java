package com.xuan.service.article;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.AdminArticleQueryDTO;
import com.xuan.dto.article.ArticleFormDTO;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.article.ArticleRowVO;

import java.util.List;

/**
 * 后台文章和回收站操作，按各项授权限制作者。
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
}
