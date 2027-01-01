package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.ArticleStatusEnum;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.mapper.ArticleLikeMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.ArticleTagMapper;
import xyz.xuan.server.mapper.PageViewMapper;
import xyz.xuan.server.service.ArticleTrashService;
import xyz.xuan.server.service.SiteSettingService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 批量回收、恢复及永久删除文章
 */
@Service
@RequiredArgsConstructor
public class ArticleTrashServiceImpl implements ArticleTrashService {

    private final ArticleMapper articleMapper;
    private final ArticleContentMapper articleContentMapper;
    private final ArticleTagMapper articleTagMapper;
    private final ArticleCommentMapper articleCommentMapper;
    private final ArticleLikeMapper articleLikeMapper;
    private final PageViewMapper pageViewMapper;
    private final SiteSettingService siteSettingService;
    private final Clock clock;

    /**
     * 先核对整批文章归属。重复回收不延期，恢复时清除驳回原因和回收时间
     *
     * @param articleIds 文章 ID 列表
     * @param inTrash    1 回收，0 恢复
     * @throws BusinessException 文章不存在、无权操作或回收状态冲突
     */
    @Override
    @Transactional
    public void updateArticleTrash(List<Long> articleIds, Integer inTrash) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        String permission = "blog:article:trash";
        if (inTrash == 0) {
            permission = "blog:article:restore";
        }
        boolean canManageAll = admin.hasPermission(permission);
        if (!canManageAll) {
            admin.checkPermission(permission + ":own");
        }

        List<Long> uniqueIds = articleIds.stream().distinct().toList();
        List<Article> articles = articleMapper.selectList(Wrappers.<Article>lambdaQuery()
                .select(Article::getId, Article::getAuthorId, Article::getTrashTime)
                .in(Article::getId, uniqueIds));
        if (articles.size() != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        Long userId = admin.getLoginIdAsLong();
        if (!canManageAll) {
            for (Article article : articles) {
                if (!article.getAuthorId().equals(userId)) {
                    throw new BusinessException(403, "无权操作他人文章");
                }
            }
        }

        LambdaUpdateWrapper<Article> changes = Wrappers.<Article>lambdaUpdate()
                .eq(!canManageAll, Article::getAuthorId, userId);
        if (inTrash == 1) {
            uniqueIds = articles.stream()
                    .filter(article -> article.getTrashTime() == null)
                    .map(Article::getId)
                    .toList();
            if (uniqueIds.isEmpty()) {
                return;
            }

            SiteSetting siteSetting = siteSettingService.getCurrentSiteSetting();
            LocalDateTime trashTime = LocalDateTime.now(clock);
            LocalDateTime purgeTime = null;
            if (siteSetting.getArticleTrashDays() > 0) {
                purgeTime = trashTime.plusDays(siteSetting.getArticleTrashDays());
            }
            changes.isNull(Article::getTrashTime)
                    .set(Article::getTrashTime, trashTime)
                    .set(Article::getPurgeTime, purgeTime);
        } else {
            changes.isNotNull(Article::getTrashTime)
                    .set(Article::getStatus, ArticleStatusEnum.DRAFT.getCode())
                    .set(Article::getRejectReason, null)
                    .set(Article::getTrashTime, null)
                    .set(Article::getPurgeTime, null);
        }
        int updated = articleMapper.update(null, changes.in(Article::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(409, "文章回收状态不符");
        }
    }

    /**
     * 手动删除前核对去重后的所有目标均在回收站
     *
     * @param articleIds 文章 ID 列表
     * @throws BusinessException 目标不在回收站或删除数量不符
     */
    @Override
    @Transactional
    public void purgeArticles(List<Long> articleIds) {
        List<Long> uniqueIds = articleIds.stream().distinct().toList();
        long trashedCount = articleMapper.selectCount(Wrappers.<Article>lambdaQuery()
                .in(Article::getId, uniqueIds)
                .isNotNull(Article::getTrashTime));
        if (trashedCount != uniqueIds.size()) {
            throw new BusinessException(409, "文章不在回收站");
        }
        deleteTrashedArticles(uniqueIds, null);
    }

    /**
     * 按到期时间和 ID 升序选取最多 100 篇，查询和最终删除使用同一截止时刻
     *
     * @return 本批删除篇数
     */
    @Override
    @Transactional
    public int purgeExpiredArticles() {
        LocalDateTime cutoff = LocalDateTime.now(clock);
        List<Long> articleIds = articleMapper.selectObjs(Wrappers.<Article>lambdaQuery()
                .select(Article::getId)
                .isNotNull(Article::getTrashTime)
                .le(Article::getPurgeTime, cutoff)
                .orderByAsc(Article::getPurgeTime, Article::getId)
                .last("LIMIT 100"));
        if (articleIds.isEmpty()) {
            return 0;
        }
        deleteTrashedArticles(articleIds, cutoff);
        return articleIds.size();
    }

    /**
     * 清理关联并保留访问明细，主表删除数量不符时回滚整批
     *
     * @param articleIds 本批目标文章 ID
     * @param cutoff     定时清理的截止时刻，手动删除时为空
     */
    private void deleteTrashedArticles(List<Long> articleIds, LocalDateTime cutoff) {
        articleContentMapper.deleteByIds(articleIds);
        articleTagMapper.delete(Wrappers.<ArticleTag>lambdaQuery().in(ArticleTag::getArticleId, articleIds));
        articleCommentMapper.delete(Wrappers.<ArticleComment>lambdaQuery().in(ArticleComment::getArticleId, articleIds));
        articleLikeMapper.delete(Wrappers.<ArticleLike>lambdaQuery().in(ArticleLike::getArticleId, articleIds));
        pageViewMapper.update(null, Wrappers.<PageView>lambdaUpdate()
                .in(PageView::getArticleId, articleIds)
                .set(PageView::getArticleId, null));

        int deleted = articleMapper.delete(Wrappers.<Article>lambdaQuery()
                .in(Article::getId, articleIds)
                .isNotNull(Article::getTrashTime)
                .le(cutoff != null, Article::getPurgeTime, cutoff));
        if (deleted != articleIds.size()) {
            throw new BusinessException(409, "回收站文章删除数量不符");
        }
    }
}
