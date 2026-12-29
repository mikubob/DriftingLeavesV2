package com.xuan.service.article.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.AdminArticleQueryDTO;
import com.xuan.dto.ArticleFormDTO;
import com.xuan.dto.ArticleQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.article.BlogArticleContent;
import com.xuan.entity.article.BlogArticleLike;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.entity.article.BlogTag;
import com.xuan.entity.interaction.BlogComment;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.system.SysUser;
import com.xuan.mapper.article.ArticleContentMapper;
import com.xuan.mapper.article.ArticleLikeMapper;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.mapper.article.CategoryMapper;
import com.xuan.mapper.article.TagMapper;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 文章公开阅读、后台编辑与回收站管理。
 */
@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements IArticleService {

    private final ArticleMapper articleMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final ArticleContentMapper articleContentMapper;
    private final ArticleTagMapper articleTagMapper;
    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;
    private final UserMapper userMapper;
    private final ArticleLikeMapper articleLikeMapper;
    private final CommentMapper commentMapper;
    private final PageViewMapper pageViewMapper;
    private final IMediaReferenceService mediaReferenceService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock databaseClock;

    @Override
    public Page<ArticleRowVO> pageArticles(AdminArticleQueryDTO adminArticleQueryDTO) {
        // 1. 先按作者范围分页，标签关联不参与分页计数。
        Page<ArticleRowVO> page = new Page<>(adminArticleQueryDTO.getPage(), adminArticleQueryDTO.getPageSize());
        String keyword = LikeUtil.escape(adminArticleQueryDTO.getKeyword());
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:query");
        List<ArticleRowVO> articles = articleMapper.selectArticleRows(page, adminArticleQueryDTO, authorId, null,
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
        // 1. 编辑后回读沿用写入时的作者范围，越权和记录缺失都返回 404。
        List<ArticleRowVO> articles = articleMapper.selectArticleRows(null, null, authorId, articleId, null);
        if (articles.isEmpty()) {
            throw articleNotFound();
        }

        // 2. 补齐编辑器需要的正文和关联 ID。
        fillArticleTags(articles);
        ArticleDetailVO articleDetail = BeanUtil.copyProperties(articles.getFirst(), ArticleDetailVO.class);
        if (articleDetail.getCategory() != null) {
            articleDetail.setCategoryId(articleDetail.getCategory().getCategoryId());
        }
        articleDetail.setTagIds(articleDetail.getTags().stream().map(TagVO::getTagId).toList());
        articleDetail.setMarkdownContent(markdown(articleId));
        return articleDetail;
    }

    /** 按文章 ID 读取编辑和展示共用的原文，未保存正文时返回空串。 */
    private String markdown(Long articleId) {
        BlogArticleContent content = articleContentMapper.selectById(articleId);
        return content == null ? "" : content.getMarkdownContent();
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
     * 同时核对归属和回收状态，越权时不透露记录是否存在。
     *
     * @param articleIds 所选文章
     * @param authorId 限定作者
     * @param trash 是否要求在回收站
     * @return 整批原记录
     */
    private List<BlogArticle> requireArticles(List<Long> articleIds, Long authorId, boolean trash) {
        // 1. 先核齐有权操作的文章，不能通过回收状态探测他人的记录。
        IdUtil.requireIds(articleIds);
        List<BlogArticle> articles = articleMapper.selectList(new LambdaQueryWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, articleIds)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .orderByAsc(BlogArticle::getArticleId));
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
    public ArticleDetailVO addArticle(ArticleFormDTO articleFormDTO) {
        // 1. 直接发布还需要发布权。新建不能跳到下架状态。
        saTokenAuthorization.getAllowedAuthorId("blog:article:create");
        int status = articleFormDTO.getStatus() == null ? 0 : articleFormDTO.getStatus();
        if (status == 2) {
            throw articleStatusConflict();
        }
        if (status == 1) {
            saTokenAuthorization.getAllowedAuthorId("blog:article:publish");
        }
        BlogArticle article = BeanUtil.copyProperties(articleFormDTO, BlogArticle.class);
        article.setAuthorId(StpUtil.getLoginIdAsLong());
        article.setStatus(status);
        validateArticle(article, articleFormDTO.getMarkdownContent());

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
        saveArticleContentAndTags(article.getArticleId(), articleFormDTO, true);
        boolean notifySubscribers = status == 1 && article.getVisibility() == 1;
        eventPublisher.publishEvent(new ArticleChangedEvent(
                notifySubscribers ? List.of(article.getArticleId()) : List.of()));
        return getArticleDetail(article.getArticleId(), article.getAuthorId());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ArticleDetailVO updateArticle(Long articleId, ArticleFormDTO articleFormDTO) {
        // 1. 先按编辑范围查原状态，再决定是否需要叠加发布权。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:update");
        BlogArticle originalArticle = requireArticles(List.of(articleId), authorId, false).getFirst();
        int status = articleFormDTO.getStatus() == null ? originalArticle.getStatus() : articleFormDTO.getStatus();
        if (originalArticle.getStatus() == 1 || originalArticle.getStatus() != status) {
            Long allowedAuthorId = saTokenAuthorization.getAllowedAuthorId("blog:article:update", "blog:article:publish");
            if (allowedAuthorId != null && !allowedAuthorId.equals(originalArticle.getAuthorId())) {
                throw articleNotFound();
            }
        }
        checkArticleStatusChange(originalArticle, status);
        BlogArticle article = BeanUtil.copyProperties(articleFormDTO, BlogArticle.class);
        article.setArticleId(articleId);
        article.setStatus(status);
        validateArticle(article, articleFormDTO.getMarkdownContent());

        // 2. 更新限定原状态和作者。非空字段来自表单，可清空的三项显式写空。
        boolean firstPublish = status == 1 && originalArticle.getPublishTime() == null;
        LambdaUpdateWrapper<BlogArticle> update = buildArticleStatusUpdate(originalArticle, status)
                .set(article.getCoverUrl() == null, BlogArticle::getCoverUrl, null)
                .set(article.getCategoryId() == null, BlogArticle::getCategoryId, null)
                .set(article.getOriginalUrl() == null, BlogArticle::getOriginalUrl, null);
        int updatedCount = articleMapper.update(article, update);
        if (updatedCount == 0) {
            BlogArticle currentArticle = requireArticles(List.of(articleId), originalArticle.getAuthorId(), false)
                    .getFirst();
            if (firstPublish || originalArticle.getStatus() != status || currentArticle.getStatus() != status
                    || !Objects.equals(currentArticle.getPublishTime(), originalArticle.getPublishTime())) {
                throw articleStatusConflict();
            }
        }

        // 3. 主表写入成功才替换正文和关联。任何一步失败都不发送通知。
        saveArticleContentAndTags(articleId, articleFormDTO, false);
        eventPublisher.publishEvent(new ArticleChangedEvent(
                firstPublish && article.getVisibility() == 1 ? List.of(articleId) : List.of()));
        return getArticleDetail(articleId, originalArticle.getAuthorId());
    }

    /**
     * 写原文时清空旧 HTML，完整替换本篇的标签。
     *
     * @param articleId 文章 ID
     * @param articleFormDTO 文章表单
     * @param create 是否首次写入
     */
    private void saveArticleContentAndTags(Long articleId, ArticleFormDTO articleFormDTO, boolean create) {
        // 1. 编辑时清掉上次渲染的 HTML，正文缺失时回滚主表修改。
        BlogArticleContent articleContent = BlogArticleContent.builder()
                .articleId(articleId)
                .markdownContent(articleFormDTO.getMarkdownContent())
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
        if (!articleFormDTO.getTagIds().isEmpty()) {
            articleTagMapper.insertArticleTags(articleId, articleFormDTO.getTagIds());
        }
        checkCategoryAndTags(articleFormDTO.getCategoryId(), articleFormDTO.getTagIds());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateArticleStatus(List<Long> articleIds, Integer status) {
        // 1. 核齐整批目标，不能发布回收站文章。
        Long authorId = saTokenAuthorization.getAllowedAuthorId("blog:article:publish");
        List<BlogArticle> articles = requireArticles(articleIds, authorId, false);
        Set<Long> firstPublished = new HashSet<>();
        for (BlogArticle article : articles) {
            checkArticleStatusChange(article, status);
            if (status.equals(article.getStatus())) {
                continue;
            }
            // 2. 只有命中原状态的请求才能写入首发时间。
            Long articleId = article.getArticleId();
            BlogArticle change = new BlogArticle();
            change.setStatus(status);
            if (articleMapper.update(change, buildArticleStatusUpdate(article, status)) == 0) {
                requireArticles(List.of(articleId), article.getAuthorId(), false);
                throw articleStatusConflict();
            }
            if (status == 1 && article.getPublishTime() == null) {
                firstPublished.add(articleId);
            }
        }

        // 3. 整批回读一次，同时核对最新状态、正文和关联。
        List<Long> notifyIds = new ArrayList<>();
        for (BlogArticle article : requireArticles(articleIds, authorId, false)) {
            if (!status.equals(article.getStatus())) {
                throw articleStatusConflict();
            }
            if (status == 1) {
                Long articleId = article.getArticleId();
                List<Long> tagIds = articleTagMapper.selectObjs(new LambdaQueryWrapper<BlogArticleTag>()
                        .select(BlogArticleTag::getTagId)
                        .eq(BlogArticleTag::getArticleId, articleId));
                validateArticle(article, markdown(articleId));
                checkCategoryAndTags(article.getCategoryId(), tagIds);
                if (article.getVisibility() == 1 && firstPublished.contains(articleId)) {
                    notifyIds.add(articleId);
                }
            }
        }
        eventPublisher.publishEvent(new ArticleChangedEvent(notifyIds));
    }

    /**
     * 首发时间只能从空写到有值，避免下架再发布时覆盖。
     *
     * @param originalArticle 原文章
     * @param status 新状态
     * @return 包含归属、回收站和状态条件的更新
     */
    private LambdaUpdateWrapper<BlogArticle> buildArticleStatusUpdate(BlogArticle originalArticle, int status) {
        boolean unpublished = originalArticle.getPublishTime() == null;
        return new LambdaUpdateWrapper<BlogArticle>()
                .eq(BlogArticle::getArticleId, originalArticle.getArticleId())
                .eq(BlogArticle::getAuthorId, originalArticle.getAuthorId())
                .eq(BlogArticle::getStatus, originalArticle.getStatus())
                .isNull(BlogArticle::getDeletedAt)
                .isNull(unpublished, BlogArticle::getPublishTime)
                .isNotNull(!unpublished, BlogArticle::getPublishTime)
                .set(unpublished && status == 1, BlogArticle::getPublishTime, LocalDateTime.now(databaseClock));
    }

    /**
     * 草稿不能直接下架，已离开草稿的文章不能退回草稿。
     *
     * @param originalArticle 原文章
     * @param status 目标状态
     */
    private void checkArticleStatusChange(BlogArticle originalArticle, int status) {
        if (originalArticle.getStatus() == 0 && status == 2 || originalArticle.getStatus() != 0 && status == 0) {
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
     * @param categoryId 分类 ID
     * @param tagIds 标签 ID 列表
     */
    private void checkCategoryAndTags(Long categoryId, List<Long> tagIds) {
        // 1. 没有选择分类时允许清空，已经删除的分类不能继续使用。
        if (categoryId != null && categoryMapper.selectById(categoryId) == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请重新选择分类和标签");
        }

        // 2. 空数组表示清空标签。其余情况只核对数量，不需要加载标签详情。
        if (tagIds.isEmpty()) {
            return;
        }
        if (tagIds.size() > 20 || tagMapper.selectCount(new LambdaQueryWrapper<BlogTag>()
                .in(BlogTag::getTagId, tagIds)) != tagIds.size()) {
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
        requireArticles(articleIds, authorId, true);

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

        // 3. 再次限定回收状态。若有文章已被恢复，前面的清理一起回滚。
        int deletedCount = articleMapper.delete(new LambdaQueryWrapper<BlogArticle>()
                .in(BlogArticle::getArticleId, articleIds)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .isNotNull(BlogArticle::getDeletedAt));
        if (deletedCount != articleIds.size()) {
            long remainingCount = articleMapper.selectCount(new LambdaQueryWrapper<BlogArticle>()
                    .in(BlogArticle::getArticleId, articleIds)
                    .eq(authorId != null, BlogArticle::getAuthorId, authorId));
            if (remainingCount + deletedCount < articleIds.size()) {
                throw articleNotFound();
            }
            throw articleStatusConflict();
        }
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
    public IPage<ArticleVO> pagePublicArticles(ArticleQueryDTO articleQueryDTO) {
        // 1. 未来月份没有公开文章，直接返回空页，避免计算超出数据库范围的下月起点。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        Page<ArticleVO> page = new Page<>(articleQueryDTO.getPage(), articleQueryDTO.getPageSize());
        LocalDateTime monthStart = articleQueryDTO.getMonth() == null ? null
                : YearMonth.parse(articleQueryDTO.getMonth()).atDay(1).atStartOfDay();
        if (monthStart != null && monthStart.isAfter(now)) {
            return page;
        }

        // 2. 按时间范围查询以保留发布时间索引，关键词按字面包含匹配。
        String keyword = LikeUtil.escape(articleQueryDTO.getKeyword());
        page.setRecords(articleMapper.selectPublicArticles(page, articleQueryDTO, null,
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
        List<ArticleVO> articles = articleMapper.selectPublicArticles(null, null, slug, null, null, null, now);
        if (articles.isEmpty()) {
            throw articleNotFound();
        }
        fillPublicArticleTags(articles);
        PublicDetailVO detail = BeanUtil.copyProperties(articles.getFirst(), PublicDetailVO.class);
        detail.setMarkdownContent(markdown(detail.getArticleId()));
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
