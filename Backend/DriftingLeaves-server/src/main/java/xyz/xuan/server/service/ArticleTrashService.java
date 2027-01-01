package xyz.xuan.server.service;

import java.util.List;

/**
 * 文章回收站管理和到期清理
 */
public interface ArticleTrashService {

    /**
     * 按归属批量回收或恢复文章
     *
     * @param articleIds 文章 ID 列表
     * @param inTrash    1 回收，0 恢复
     */
    void updateArticleTrash(List<Long> articleIds, Integer inTrash);

    /**
     * 永久删除选中的回收站文章，无需等待到期
     *
     * @param articleIds 文章 ID 列表
     */
    void purgeArticles(List<Long> articleIds);

    /**
     * 清理一批到期文章
     *
     * @return 本批删除篇数，0 表示已无到期文章
     */
    int purgeExpiredArticles();
}
