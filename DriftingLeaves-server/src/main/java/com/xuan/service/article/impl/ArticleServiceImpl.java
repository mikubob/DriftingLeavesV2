package com.xuan.service.article.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.ListUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminArticleQueryDTO;
import com.xuan.dto.ArticleFormDTO;
import com.xuan.dto.ArticleQueryDTO;
import com.xuan.dto.BatchStatusDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.article.BlogArticleContent;
import com.xuan.entity.article.BlogArticleLike;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.entity.interaction.BlogComment;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.system.SysUser;
import com.xuan.mapper.article.ArticleContentMapper;
import com.xuan.mapper.article.ArticleLikeMapper;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.mapper.interaction.CommentMapper;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.article.ArticleChangedEvent;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.article.IArticleService;
import com.xuan.service.media.IMediaReferenceService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.MarkdownUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.article.ArticleLinkVO;
import com.xuan.vo.article.ArticleRowVO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;
import com.xuan.vo.article.PublicTagVO;
import com.xuan.vo.article.TagVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 文章公开阅读、后台编辑与回收站管理。
 */
@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements IArticleService {

    /** 每篇原文最多 1 MiB，按小批次读取，避免同时加载整批大字段。 */
    private static final int CONTENT_BATCH_SIZE = 8;

    private final ArticleMapper articleMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final ArticleContentMapper articleContentMapper;
    private final ArticleTagMapper articleTagMapper;
    private final UserMapper userMapper;
    private final ArticleLikeMapper articleLikeMapper;
    private final CommentMapper commentMapper;
    private final PageViewMapper pageViewMapper;
    private final IMediaReferenceService mediaReferenceService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock databaseClock;

    @Override
    public Page<ArticleRowVO> pageArticles(AdminArticleQueryDTO query) {
        // 1. 先按作者范围分页，标签关联不参与分页计数。
        Page<ArticleRowVO> page = new Page<>(query.getPage(), query.getPageSize());
        String keyword = LikeUtil.escape(query.getKeyword());
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:query");
        List<ArticleRowVO> articles = articleMapper.selectArticleRows(page, query, authorId,
                keyword == null ? null : "%" + keyword + "%");

        // 2. 只为本页文章补齐标签，保留没有标签的文章。
        fillArticleTags(articles);
        page.setRecords(articles);
        return page;
    }

    @Override
    public ArticleDetailVO getArticleById(Long articleId) {
        return getArticleDetail(articleId, saTokenAuthorization.getAllowedAuthorId("blog:article:query"));
    }

    /**
     * 编辑响应沿用写操作已核定的作者范围，不额外要求查询权。
     *
     * @param articleId 文章 ID
     * @param authorId 限定作者，全部范围时为空
     * @return 正文和当前分类、标签
     */
    private ArticleDetailVO getArticleDetail(Long articleId, Long authorId) {
        ArticleDetailVO detail = articleMapper.selectArticleDetail(articleId, authorId);
        if (detail == null) {
            throw articleNotFound();
        }
        fillArticleTags(List.of(detail));
        detail.setTagIds(detail.getTags().stream().map(TagVO::getTagId).toList());
        return detail;
    }

    /**
     * 只查当前页的关系和标签，避免关联行影响总数或分页。
     *
     * @param articles 待填充的文章
     */
    private void fillArticleTags(List<ArticleRowVO> articles) {
        if (articles.isEmpty()) {
            return;
        }

        // 1. 先确定当前页的文章，再联表读取标签，避免一篇文章占用多个分页名额。
        List<Long> articleIds = articles.stream().map(ArticleRowVO::getArticleId).toList();
        Map<Long, ArticleRowVO> tagsByArticleId = articleTagMapper.selectTagsByArticleIds(articleIds);

        // 2. 沿用文章原顺序，未绑定标签时返回空数组。
        for (ArticleRowVO article : articles) {
            ArticleRowVO taggedArticle = tagsByArticleId.get(article.getArticleId());
            article.setTags(taggedArticle == null ? List.of() : taggedArticle.getTags());
        }
    }

    /**
     * 在写事务内按主键顺序锁定本人或全站的文章，避免校验和写入之间被发布、恢复或删除。
     *
     * @param articleIds 所选文章
     * @param authorId 限定作者
     * @param trash 是否要求在回收站
     * @return 整批原记录
     */
    private List<BlogArticle> lockArticles(List<Long> articleIds, Long authorId, boolean trash) {
        // 1. 先核齐有权操作的文章，不能通过回收状态探测他人的记录。
        IdUtil.requireIds(articleIds);
        List<BlogArticle> articles = articleMapper.selectList(new LambdaQueryWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, articleIds)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .orderByAsc(BlogArticle::getArticleId)
                .last("FOR UPDATE"));
        if (articles.size() != articleIds.size()) {
            throw articleNotFound();
        }

        // 2. 正常文章和回收站文章不能混在同一批次。
        if (articles.stream().anyMatch(article -> (article.getDeletedAt() != null) != trash)) {
            throw articleStatusConflict();
        }
        return articles;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ArticleDetailVO addArticle(ArticleFormDTO form) {
        // 1. 直接发布还需要发布权。新建不能跳到下架状态。
        saTokenAuthorization.getAllowedAuthorId("blog:article:create");
        int status = form.getStatus() == null ? 0 : form.getStatus();
        if (status == 2) {
            throw articleStatusConflict();
        }
        if (status == 1) {
            saTokenAuthorization.getAllowedAuthorId("blog:article:publish");
        }
        BlogArticle article = BeanUtil.copyProperties(form, BlogArticle.class);
        article.setAuthorId(StpUtil.getLoginIdAsLong());
        article.setStatus(status);
        validateArticle(article, form.getMarkdownContent());

        // 2. 文件检查后再核对作者，避免给已经删除的账号增加归属。
        if (!userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, article.getAuthorId())
                .eq(SysUser::getStatus, 1))) {
            throw articleNotFound();
        }
        if (status == 1) {
            article.setPublishTime(LocalDateTime.now(databaseClock));
        }

        // 3. 主表生成 ID 后再写正文和标签，提交成功才刷新缓存和通知订阅者。
        articleMapper.insert(article);
        saveArticleContentAndTags(article.getArticleId(), form, true);
        boolean notifySubscribers = status == 1 && article.getVisibility() == 1;
        eventPublisher.publishEvent(new ArticleChangedEvent(
                notifySubscribers ? List.of(article.getArticleId()) : List.of()));
        return getArticleDetail(article.getArticleId(), article.getAuthorId());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ArticleDetailVO updateArticle(Long articleId, ArticleFormDTO form) {
        // 1. 先按编辑范围查原状态，再决定是否需要叠加发布权。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:update");
        BlogArticle original = lockArticles(List.of(articleId), authorId, false).getFirst();
        int status = form.getStatus() == null ? original.getStatus() : form.getStatus();
        if (original.getStatus() == 1 || original.getStatus() != status) {
            Long allowedAuthorId = saTokenAuthorization.getAllowedAuthorId("blog:article:update", "blog:article:publish");
            if (allowedAuthorId != null && !allowedAuthorId.equals(original.getAuthorId())) {
                throw articleNotFound();
            }
        }
        checkArticleStatusChange(original, status);
        BlogArticle article = BeanUtil.copyProperties(form, BlogArticle.class);
        article.setArticleId(articleId);
        article.setStatus(status);
        validateArticle(article, form.getMarkdownContent());

        // 2. 当前事务已锁定这篇文章，首发时间只写一次，三个可清空字段显式写入 null。
        boolean firstPublish = status == 1 && original.getPublishTime() == null;
        if (firstPublish) {
            article.setPublishTime(LocalDateTime.now(databaseClock));
        }
        articleMapper.update(article, new LambdaUpdateWrapper<BlogArticle>()
                .eq(BlogArticle::getArticleId, articleId)
                .set(article.getCoverUrl() == null, BlogArticle::getCoverUrl, null)
                .set(article.getCategoryId() == null, BlogArticle::getCategoryId, null)
                .set(article.getOriginalUrl() == null, BlogArticle::getOriginalUrl, null));

        // 3. 主表写入成功才替换正文和关联。任何一步失败都不发送通知。
        saveArticleContentAndTags(articleId, form, false);
        eventPublisher.publishEvent(new ArticleChangedEvent(
                firstPublish && article.getVisibility() == 1 ? List.of(articleId) : List.of()));
        return getArticleDetail(articleId, original.getAuthorId());
    }

    /**
     * 写原文时清空旧 HTML，完整替换本篇的标签。
     *
     * @param articleId 文章 ID
     * @param form 文章表单
     * @param create 是否首次写入
     */
    private void saveArticleContentAndTags(Long articleId, ArticleFormDTO form, boolean create) {
        // 1. 编辑时清掉上次渲染的 HTML，正文缺失时回滚主表修改。
        BlogArticleContent articleContent = BlogArticleContent.builder()
                .articleId(articleId)
                .markdownContent(form.getMarkdownContent())
                .build();
        if (create) {
            articleContentMapper.insert(articleContent);
        } else {
            int updated = articleContentMapper.update(articleContent, new LambdaUpdateWrapper<BlogArticleContent>()
                    .eq(BlogArticleContent::getArticleId, articleId)
                    .set(BlogArticleContent::getHtmlContent, null));
            if (updated == 0 && !articleContentMapper.exists(new LambdaQueryWrapper<BlogArticleContent>()
                    .eq(BlogArticleContent::getArticleId, articleId))) {
                throw articleStatusConflict();
            }
            articleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>()
                    .eq(BlogArticleTag::getArticleId, articleId));
        }

        // 2. 空列表表示清空标签。写入后再检查分类和标签是否仍然存在。
        if (!form.getTagIds().isEmpty()) {
            articleTagMapper.insertArticleTags(articleId, form.getTagIds());
        }
        checkCategoryAndTags(List.of(articleId));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateArticleStatus(BatchStatusDTO form) {
        // 1. 一次锁定有权操作的整批文章，并按变更前的状态确定首发通知。
        List<Long> ids = form.getIds();
        int status = form.getStatus();
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:publish");
        List<BlogArticle> articles = lockArticles(ids, authorId, false);
        List<Long> notifyIds = new ArrayList<>();
        for (BlogArticle article : articles) {
            checkArticleStatusChange(article, status);
            if (status == 1 && article.getStatus() != 1 && article.getPublishTime() == null
                    && article.getVisibility() == 1) {
                notifyIds.add(article.getArticleId());
            }
            article.setStatus(status);
        }

        // 2. 发布前分批检查大字段，整批核对分类和标签。下架无需读取正文。
        if (status == 1) {
            for (List<BlogArticle> batch : ListUtil.partition(articles, CONTENT_BATCH_SIZE)) {
                validateArticleContents(batch);
            }
            checkCategoryAndTags(ids);
        }

        // 3. 一次更新所有状态有变化的文章。再次发布保留首发时间，重复请求不刷新编辑时间。
        articleMapper.update(new BlogArticle(), new LambdaUpdateWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, ids)
                .ne(BlogArticle::getStatus, status)
                .set(BlogArticle::getStatus, status)
                .setSql(status == 1, "publish_time = COALESCE(publish_time, {0})", LocalDateTime.now(databaseClock)));
        eventPublisher.publishEvent(new ArticleChangedEvent(notifyIds));
    }

    /**
     * 按文章 ID 顺序校验一批正文，缺失的正文按空串拒绝发布。
     *
     * @param articles 已核对归属和状态的非空文章列表
     */
    private void validateArticleContents(List<BlogArticle> articles) {
        // 用结果处理器收集本批原文，避免 MyBatis 一级缓存保留前面批次的大字段。
        Map<Long, String> markdown = new HashMap<>();
        articleContentMapper.selectList(new LambdaQueryWrapper<BlogArticleContent>()
                .select(BlogArticleContent::getArticleId, BlogArticleContent::getMarkdownContent)
                .in(BlogArticleContent::getArticleId, articles.stream().map(BlogArticle::getArticleId).toList()),
                context -> {
                    BlogArticleContent content = context.getResultObject();
                    markdown.put(content.getArticleId(), content.getMarkdownContent());
                });
        for (BlogArticle article : articles) {
            validateArticle(article, markdown.getOrDefault(article.getArticleId(), ""));
        }
    }

    /**
     * 草稿不能直接下架，已离开草稿的文章不能退回草稿。
     *
     * @param original 原文章
     * @param status 目标状态
     */
    private void checkArticleStatusChange(BlogArticle original, int status) {
        if (original.getStatus() == 0 && status == 2 || original.getStatus() != 0 && status == 0) {
            throw articleStatusConflict();
        }
    }

    /**
     * 保存和列表发布共用校验，不依赖客户端上一次打开编辑器的结果。
     *
     * @param article 即将保存或发布的文章
     * @param markdownContent 正文
     */
    private void validateArticle(BlogArticle article, String markdownContent) {
        // 1. 按 UTF-8 字节数限制正文，发布时还要检查正文和来源。
        if (markdownContent.getBytes(StandardCharsets.UTF_8).length > 1024 * 1024) {
            throw new IllegalArgumentException("正文不能超过 1 MiB");
        }
        if (article.getStatus() == 1 && markdownContent.isBlank()) {
            throw new IllegalArgumentException("发布前请填写正文");
        }
        String originalUrl = article.getOriginalUrl();
        if (originalUrl == null ? article.getArticleType() != 1 : !UrlUtil.isWebUrl(URI.create(originalUrl))) {
            throw new IllegalArgumentException("请填写有效的原文地址");
        }

        // 2. 正文和来源合法后再核对附件。
        mediaReferenceService.checkArticleFiles(article.getArticleId(), article.getCoverUrl(), markdownContent);
    }

    /**
     * 隐藏分类仍然可用，删除的分类和标签不能继续挂到文章上。
     *
     * @param articleIds 保存或发布的非空文章 ID 列表
     */
    private void checkCategoryAndTags(List<Long> articleIds) {
        if (articleMapper.countValidArticleLinks(articleIds, ArticleFormDTO.MAX_TAGS) != articleIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请重新选择分类和标签");
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchRecycleArticles(List<Long> articleIds) {
        // 1. 作者范围和回收状态由更新条件限定，数量不足时整批回滚。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:delete");
        IdUtil.requireIds(articleIds);

        // 2. 只写回收时间，保留发布状态和原有内容。
        int updatedCount = articleMapper.update(new BlogArticle(), new LambdaUpdateWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, articleIds)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .isNull(BlogArticle::getDeletedAt)
                .set(BlogArticle::getDeletedAt, LocalDateTime.now(databaseClock)));
        checkArticleBatchResult(articleIds, authorId, updatedCount);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchRestoreArticles(List<Long> articleIds) {
        // 1. 作者范围和回收状态由更新条件限定，数量不足时整批回滚。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:restore");
        IdUtil.requireIds(articleIds);

        // 2. 恢复后统一下架，避免未经确认就重新公开。
        int updatedCount = articleMapper.update(new BlogArticle(), new LambdaUpdateWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, articleIds)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .isNotNull(BlogArticle::getDeletedAt)
                .set(BlogArticle::getDeletedAt, null)
                .set(BlogArticle::getStatus, 2));
        checkArticleBatchResult(articleIds, authorId, updatedCount);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchPurgeArticles(List<Long> articleIds) {
        // 1. 先核齐权限和回收状态，避免清理已恢复文章的关系。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:delete", "blog:article:purge");
        lockArticles(articleIds, authorId, true);

        // 2. 按文章清理整棵评论树。浏览历史只解除文章关联。
        articleContentMapper.deleteByIds(articleIds);
        articleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>()
                .in(BlogArticleTag::getArticleId, articleIds));
        articleLikeMapper.delete(new LambdaQueryWrapper<BlogArticleLike>()
                .in(BlogArticleLike::getArticleId, articleIds));
        commentMapper.delete(new LambdaQueryWrapper<BlogComment>()
                .in(BlogComment::getArticleId, articleIds));
        pageViewMapper.update(new LambdaUpdateWrapper<BlogPageView>()
                .in(BlogPageView::getArticleId, articleIds)
                .set(BlogPageView::getArticleId, null));

        // 3. 已锁定的回收站文章不会被并发恢复，关联和主表一同提交。
        articleMapper.deleteByIds(articleIds);
        eventPublisher.publishEvent(new ArticleChangedEvent(List.of()));
    }

    /**
     * 回收和恢复必须实际改变整批目标。
     *
     * @param articleIds 所选文章
     * @param authorId 作者限制
     * @param updatedCount 实际变化行数
     */
    private void checkArticleBatchResult(List<Long> articleIds, Long authorId, int updatedCount) {
        // 1. 区分文章已经删除和回收状态变化，任一种情况都要回滚整批操作。
        if (updatedCount != articleIds.size()) {
            if (articleMapper.selectCount(new LambdaQueryWrapper<BlogArticle>()
                    .in(BlogArticle::getArticleId, articleIds)
                    .eq(authorId != null, BlogArticle::getAuthorId, authorId)) != articleIds.size()) {
                throw articleNotFound();
            }
            throw articleStatusConflict();
        }

        // 2. 整批成功后才登记缓存刷新，回收和恢复都不发邮件。
        eventPublisher.publishEvent(new ArticleChangedEvent(List.of()));
    }

    /**
     * 对不存在和无权访问的文章返回相同的错误。
     *
     * @return 文章不存在异常
     */
    private ResponseStatusException articleNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在");
    }

    /**
     * 拒绝不符合当前发布或回收状态的操作。
     *
     * @return 文章状态冲突异常
     */
    private ResponseStatusException articleStatusConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "文章状态不允许该操作");
    }

    @Override
    @Transactional(readOnly = true)
    public IPage<ArticleVO> pagePublicArticles(ArticleQueryDTO query) {
        // 1. 未来月份没有公开文章，直接返回空页，避免计算超出数据库范围的下月起点。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        Page<ArticleVO> page = new Page<>(query.getPage(), query.getPageSize());
        LocalDateTime monthStart = query.getMonth() == null ? null
                : YearMonth.parse(query.getMonth()).atDay(1).atStartOfDay();
        if (monthStart != null && monthStart.isAfter(now)) {
            return page;
        }

        // 2. 按时间范围查询以保留发布时间索引，关键词按字面包含匹配。
        String keyword = LikeUtil.escape(query.getKeyword());
        page.setRecords(articleMapper.selectPublicArticles(page, query,
                keyword == null ? null : "%" + keyword + "%", monthStart,
                monthStart == null ? null : monthStart.plusMonths(1), now));

        // 3. 按实际命中的文章批量补齐标签，不用多对多关联参与分页。
        fillPublicArticleTags(page.getRecords());
        return page;
    }

    @Override
    @Transactional
    public PublicDetailVO getPublicArticle(String slug, boolean countView) {
        // 1. 用唯一别名和公开条件原子递增。显式保留修改时间，避免阅读影响后台编辑排序。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        if (countView && articleMapper.incrementPublicArticleViewCount(slug, now) != 1) {
            throw articleNotFound();
        }

        // 2. 列表和详情共用公开投影，按后台保存规则处理空正文。
        PublicDetailVO detail = articleMapper.selectPublicDetail(slug, now);
        if (detail == null) {
            throw articleNotFound();
        }
        fillPublicArticleTags(List.of(detail));
        long wordCount = MarkdownUtil.countArticleWords(detail.getMarkdownContent());
        detail.setWordCount(wordCount);
        detail.setReadingMinutes((int) Math.max(1, Math.ceilDiv(wordCount, 300)));

        // 3. 上下篇只按时间和 ID 定位，推荐不得通过隐藏分类暴露归属。
        detail.setPrevArticle(getAdjacentArticle(detail, now, true));
        detail.setNextArticle(getAdjacentArticle(detail, now, false));
        detail.setRelatedArticles(listRelatedArticles(detail, now));
        return detail;
    }

    @Override
    @Transactional(readOnly = true)
    public NavigationVO getArticleNavigation() {
        LocalDateTime now = LocalDateTime.now(databaseClock);
        return new NavigationVO(articleMapper.selectPublicCategories(now), articleMapper.selectPublicTags(now));
    }

    /**
     * 复用按文章分组的标签查询，仅映射三个公开字段。
     *
     * @param articles 通过公开条件筛选的文章，空页不查询
     */
    private void fillPublicArticleTags(List<ArticleVO> articles) {
        if (articles.isEmpty()) {
            return;
        }
        List<Long> articleIds = articles.stream().map(ArticleVO::getArticleId).toList();
        Map<Long, ArticleRowVO> tagsByArticleId = articleTagMapper.selectTagsByArticleIds(articleIds);
        for (ArticleVO article : articles) {
            ArticleRowVO row = tagsByArticleId.get(article.getArticleId());
            article.setTags(row == null ? List.of() : BeanUtil.copyToList(row.getTags(), PublicTagVO.class));
        }
    }

    /**
     * 按首次发布时间和 ID 联合定位，置顶不改变时间线。
     *
     * @param article 当前文章
     * @param now 公开截止时刻
     * @param previous 为真时向前查较早的一篇，否则查较晚的一篇
     * @return 相邻文章，不存在时为空
     */
    private ArticleLinkVO getAdjacentArticle(ArticleVO article, LocalDateTime now, boolean previous) {
        LambdaQueryWrapper<BlogArticle> query = ArticleMapper.publicArticles(now)
                .select(BlogArticle::getArticleId, BlogArticle::getTitle, BlogArticle::getSlug)
                .and(range -> range
                        .lt(previous, BlogArticle::getPublishTime, article.getPublishTime())
                        .gt(!previous, BlogArticle::getPublishTime, article.getPublishTime())
                        .or(tie -> tie.eq(BlogArticle::getPublishTime, article.getPublishTime())
                                .lt(previous, BlogArticle::getArticleId, article.getArticleId())
                                .gt(!previous, BlogArticle::getArticleId, article.getArticleId())))
                .orderBy(true, !previous, BlogArticle::getPublishTime, BlogArticle::getArticleId);
        List<BlogArticle> articles = articleMapper.selectPage(new Page<>(1, 1, false), query).getRecords();
        return articles.isEmpty() ? null : BeanUtil.copyProperties(articles.getFirst(), ArticleLinkVO.class);
    }

    /**
     * 选取同一展示分类下最新的其他公开文章。
     *
     * @param article 当前文章
     * @param now 公开截止时刻
     * @return 至多六篇推荐，无展示分类时为空列表
     */
    private List<ArticleLinkVO> listRelatedArticles(ArticleVO article, LocalDateTime now) {
        if (article.getCategory() == null) {
            return List.of();
        }
        LambdaQueryWrapper<BlogArticle> query = ArticleMapper.publicArticles(now)
                .select(BlogArticle::getArticleId, BlogArticle::getTitle, BlogArticle::getSlug)
                .eq(BlogArticle::getCategoryId, article.getCategory().getCategoryId())
                .ne(BlogArticle::getArticleId, article.getArticleId())
                .orderByDesc(BlogArticle::getPublishTime, BlogArticle::getArticleId);
        return articleMapper.selectPage(new Page<>(1, 6, false), query)
                .convert(related -> BeanUtil.copyProperties(related, ArticleLinkVO.class))
                .getRecords();
    }
}
