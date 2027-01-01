package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.MarkdownUtils;
import xyz.xuan.pojo.dto.admin.ArticleDTO;
import xyz.xuan.pojo.dto.admin.ArticleQueryDTO;
import xyz.xuan.pojo.dto.admin.ArticleReviewDTO;
import xyz.xuan.pojo.dto.admin.ArticleUpdateDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleContent;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.entity.Tag;
import xyz.xuan.pojo.enums.ArticleStatusEnum;
import xyz.xuan.pojo.enums.ArticleTypeEnum;
import xyz.xuan.pojo.enums.ArticleVisibilityEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.enums.VisibleEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.ArticleDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleListVO;
import xyz.xuan.pojo.vo.admin.ArticleOptionsVO;
import xyz.xuan.pojo.vo.admin.ArticleTagVO;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.CategoryMapper;
import xyz.xuan.server.mapper.TagMapper;
import xyz.xuan.server.service.ArticleService;
import xyz.xuan.server.service.ArticleTagService;
import xyz.xuan.server.service.EmailService;
import xyz.xuan.server.service.FileRecordService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 后台稿件查询、编辑、审核与发布
 */
@Service("articleService")
@RequiredArgsConstructor
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {

    private final ArticleMapper articleMapper;
    private final ArticleContentMapper articleContentMapper;
    private final ArticleTagService articleTagService;
    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;
    private final FileRecordService fileRecordService;
    private final EmailService emailService;
    private final Clock clock;

    /**
     * 限定作者范围后分页查询，按页补充标签和封面预览
     *
     * @param articleQueryDTO 分页和筛选条件
     * @return 文章分页结果
     * @throws BusinessException 仅有本人权限时指定其他作者
     */
    @Override
    public PageResult<ArticleListVO> getArticlePage(ArticleQueryDTO articleQueryDTO) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        boolean canListAll = admin.hasPermission(AuthConstants.ARTICLE_LIST);
        if (!canListAll) {
            Long userId = admin.getLoginIdAsLong();
            Long authorId = articleQueryDTO.getAuthorId();
            if (authorId != null && !authorId.equals(userId)) {
                throw new BusinessException(403, "无权查询他人文章");
            }
            articleQueryDTO.setAuthorId(userId);
        }

        Page<ArticleListVO> page = new Page<>(articleQueryDTO.getPageNum(), articleQueryDTO.getPageSize());
        Page<ArticleListVO> articles = articleMapper.selectArticlePage(page, articleQueryDTO);
        List<ArticleListVO> rows = articles.getRecords();
        if (rows.isEmpty()) {
            return PageResult.from(articles);
        }

        List<Long> articleIds = rows.stream().map(ArticleListVO::getId).toList();
        List<ArticleTag> articleTags = articleTagService.lambdaQuery()
                .select(ArticleTag::getArticleId, ArticleTag::getTagId)
                .in(ArticleTag::getArticleId, articleIds)
                .orderByAsc(ArticleTag::getId)
                .list();
        Map<Long, List<Long>> tagIdsByArticle = articleTags.stream()
                .collect(Collectors.groupingBy(ArticleTag::getArticleId,
                        Collectors.mapping(ArticleTag::getTagId, Collectors.toList())));
        List<String> covers = rows.stream()
                .map(ArticleListVO::getCover)
                .filter(Objects::nonNull)
                .toList();
        Map<String, String> coverUrls = fileRecordService.getImageUrls(covers);
        for (ArticleListVO article : rows) {
            article.setTagIds(tagIdsByArticle.getOrDefault(article.getId(), List.of()));
            if (article.getCover() != null) {
                article.setCoverUrl(coverUrls.get(article.getCover()));
            }
        }
        return PageResult.from(articles);
    }

    /**
     * 仅列出当前可选的分类和标签
     *
     * @return 编辑选项
     */
    @Override
    public ArticleOptionsVO getArticleOptions() {
        ArticleOptionsVO options = new ArticleOptionsVO();
        options.setCategories(articleMapper.selectCategoryOptions());
        options.setTags(articleMapper.selectTagOptions());
        return options;
    }

    /**
     * 按详情权限回显原文、审核进度和全部已有标签，不增加阅读量
     *
     * @param articleId 文章 ID
     * @return 后台编辑详情
     * @throws BusinessException 文章不存在或无权查看
     */
    @Override
    public ArticleDetailVO getArticleDetail(Long articleId) {
        ArticleDetailVO article = articleMapper.selectArticleDetail(articleId);
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        Long userId = admin.getLoginIdAsLong();
        if (!article.getAuthorId().equals(userId)) {
            admin.checkPermission(AuthConstants.ARTICLE_DETAILS);
        }

        List<ArticleTagVO> tags = articleMapper.selectArticleTags(articleId);
        article.setTags(tags);
        article.setTagIds(tags.stream().map(ArticleTagVO::getId).toList());
        article.setCoverUrl(fileRecordService.getImageUrl(article.getCover()));
        return article;
    }

    /**
     * 以当前账号为作者新建稿件，主表、正文和标签一并提交
     *
     * @param articleDTO 文章表单
     * @return 新增文章的 ID
     * @throws BusinessException 关联无效、别名冲突或写入失败
     */
    @Override
    @Transactional
    public Long addArticle(ArticleDTO articleDTO) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        if (articleDTO.getSubmit() == 1) {
            admin.checkPermission(AuthConstants.ARTICLE_SUBMIT);
        }
        Article article = buildArticle(articleDTO, null);
        article.setAuthorId(admin.getLoginIdAsLong());
        List<Long> tagIds = validateTags(null, articleDTO.getTagIds());
        try {
            int inserted = articleMapper.insert(article);
            if (inserted != 1) {
                throw new BusinessException(500, "文章保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.ARTICLE_SLUG_CONFLICT);
        }

        ArticleContent content = buildArticleContent(article.getId(), articleDTO.getContentMd());
        int inserted = articleContentMapper.insert(content);
        if (inserted != 1) {
            throw new BusinessException(500, "正文保存失败");
        }
        saveArticleTags(article.getId(), tagIds);
        return article.getId();
    }

    /**
     * 校验编辑范围和送审人，主表条件更新成功后才替换正文和标签
     *
     * @param articleId        文章 ID
     * @param articleUpdateDTO 文章编辑表单
     * @throws BusinessException 无权送审、稿件状态冲突、关联无效或写入失败
     */
    @Override
    @Transactional
    public void updateArticle(Long articleId, ArticleUpdateDTO articleUpdateDTO) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        Article current = getEditableArticle(articleId, admin, articleUpdateDTO.getIsTop());
        if (articleUpdateDTO.getSubmit() == 1) {
            Long userId = admin.getLoginIdAsLong();
            if (!current.getAuthorId().equals(userId)) {
                throw new BusinessException(403, "只能提交本人稿件审核");
            }
            admin.checkPermission(AuthConstants.ARTICLE_SUBMIT);
            if (current.getStatus() == ArticleStatusEnum.PENDING.getCode()) {
                throw new BusinessException(409, "待审稿须先保存为草稿");
            }
        }

        Article article = buildArticle(articleUpdateDTO, current);
        article.setId(articleId);
        article.setAuthorId(current.getAuthorId());
        article.setIsTop(articleUpdateDTO.getIsTop());
        List<Long> tagIds = validateTags(articleId, articleUpdateDTO.getTagIds());
        try {
            int updated = articleMapper.updateArticleDraft(article);
            if (updated != 1) {
                throw new BusinessException(409, "稿件状态已变化");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.ARTICLE_SLUG_CONFLICT);
        }

        ArticleContent content = buildArticleContent(articleId, articleUpdateDTO.getContentMd());
        int updated = articleContentMapper.updateById(content);
        if (updated != 1) {
            throw new BusinessException(500, "正文保存失败");
        }
        articleTagService.lambdaUpdate()
                .eq(ArticleTag::getArticleId, articleId)
                .remove();
        saveArticleTags(articleId, tagIds);
    }

    /**
     * 只审核未回收的待审稿，审核通过无需另授直接发布权限
     *
     * @param articleId        文章 ID
     * @param articleReviewDTO 审核结果
     */
    @Override
    @Transactional
    public void reviewArticle(Long articleId, ArticleReviewDTO articleReviewDTO) {
        if (articleReviewDTO.getDecision() == ArticleStatusEnum.PUBLISHED.getCode()) {
            publishArticle(articleId, true);
            return;
        }

        boolean rejected = lambdaUpdate()
                .eq(Article::getId, articleId)
                .isNull(Article::getTrashTime)
                .eq(Article::getStatus, ArticleStatusEnum.PENDING.getCode())
                .set(Article::getStatus, ArticleStatusEnum.REJECTED.getCode())
                .set(Article::getRejectReason, articleReviewDTO.getRejectReason().strip())
                .update();
        if (!rejected) {
            throw getArticleStateError(articleId);
        }
    }

    /**
     * 依目标状态分别检查发布和下架权限
     *
     * @param articleId 文章 ID
     * @param published 1 发布，0 下架
     */
    @Override
    @Transactional
    public void updateArticlePublication(Long articleId, Integer published) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        if (published == 1) {
            admin.checkPermission("blog:article:publish");
            publishArticle(articleId, false);
            return;
        }

        admin.checkPermission("blog:article:offline");
        boolean offline = lambdaUpdate()
                .eq(Article::getId, articleId)
                .isNull(Article::getTrashTime)
                .eq(Article::getStatus, ArticleStatusEnum.PUBLISHED.getCode())
                .set(Article::getStatus, ArticleStatusEnum.OFFLINE.getCode())
                .update();
        if (!offline) {
            throw getArticleStateError(articleId);
        }
    }

    /**
     * 发布文章，只有首次写入公开时间的事务提交后才通知订阅者
     *
     * @param articleId 文章 ID
     * @param reviewed  是否审核通过
     */
    private void publishArticle(Long articleId, boolean reviewed) {
        LocalDateTime now = LocalDateTime.now(clock);
        int published = articleMapper.publishArticle(articleId, reviewed, now);
        if (published != 1) {
            throw getArticleStateError(articleId);
        }

        boolean firstPublic = lambdaUpdate()
                .eq(Article::getId, articleId)
                .eq(Article::getStatus, ArticleStatusEnum.PUBLISHED.getCode())
                .isNull(Article::getTrashTime)
                .eq(Article::getVisibility, ArticleVisibilityEnum.PUBLIC.getCode())
                .isNull(Article::getFirstPublicTime)
                .set(Article::getFirstPublicTime, now)
                .update();
        if (!firstPublic) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 提交后异步投递，回滚时不发送
             */
            @Override
            public void afterCommit() {
                emailService.sendArticleNotifications(articleId);
            }
        });
    }

    /**
     * 状态更新未命中时区分文章缺失和状态冲突
     *
     * @param articleId 文章 ID
     * @return 对应的业务异常
     */
    private BusinessException getArticleStateError(Long articleId) {
        boolean articleExists = articleMapper.exists(Wrappers.<Article>lambdaQuery()
                .eq(Article::getId, articleId));
        if (!articleExists) {
            return new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        return new BusinessException(409, "文章已回收或当前状态不可操作");
    }

    /**
     * 校验新稿的新增权限或已有稿件的编辑范围，按实际上传人登记
     *
     * @param articleId  已有文章 ID，新稿为空
     * @param uploadEnum 封面或正文插图
     * @param file       单张图片
     * @return 对象键和预览地址
     */
    @Override
    public ImageUploadVO uploadArticleImage(Long articleId, UploadEnum uploadEnum, MultipartFile file) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        if (articleId == null) {
            admin.checkPermission(AuthConstants.ARTICLE_ADD);
        } else {
            admin.checkPermissionOr(AuthConstants.ARTICLE_UPDATE, AuthConstants.ARTICLE_UPDATE_OWN);
            getEditableArticle(articleId, admin, null);
        }
        return fileRecordService.uploadImage(file, uploadEnum, admin.getLoginIdAsLong(), articleId);
    }

    /**
     * 只允许编辑未回收文章，修改他人稿件或指定置顶时须有全站编辑权限
     *
     * @param articleId 文章 ID
     * @param admin     后台会话
     * @param isTop     本次置顶设置，未指定时为空
     * @return 原稿资料
     * @throws BusinessException 文章不存在或不可编辑
     */
    private Article getEditableArticle(Long articleId, StpLogic admin, Integer isTop) {
        Article article = getById(articleId);
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        Long userId = admin.getLoginIdAsLong();
        if (!article.getAuthorId().equals(userId) || isTop != null) {
            admin.checkPermission(AuthConstants.ARTICLE_UPDATE);
        }
        if (article.getTrashTime() != null) {
            throw new BusinessException(409, "回收站文章不可编辑");
        }
        return article;
    }

    /**
     * 核对分类和新选封面，按表单生成稿件资料
     *
     * @param articleDTO 文章表单
     * @param current    原稿，新建时为空
     * @return 本次保存的稿件字段
     * @throws BusinessException 分类不存在、新选隐藏分类或封面无效
     */
    private Article buildArticle(ArticleDTO articleDTO, Article current) {
        Article article = BeanUtil.copyProperties(articleDTO, Article.class, "isTop");
        article.setTitle(articleDTO.getTitle().strip());
        article.setUpdateTime(LocalDateTime.now(clock));
        article.setStatus(ArticleStatusEnum.DRAFT.getCode());
        if (articleDTO.getSubmit() == 1) {
            article.setStatus(ArticleStatusEnum.PENDING.getCode());
        }
        if (article.getArticleType() == ArticleTypeEnum.ORIGINAL.getCode()) {
            article.setOriginalAuthor(null);
            article.setSourceUrl(null);
        } else {
            article.setOriginalAuthor(articleDTO.getOriginalAuthor().strip());
            article.setSourceUrl(articleDTO.getSourceUrl().strip());
        }

        Long categoryId = article.getCategoryId();
        if (categoryId != null) {
            Category category = categoryMapper.selectById(categoryId);
            if (category == null) {
                throw new BusinessException(404, MessageConstants.CATEGORY_NOT_FOUND);
            }
            boolean retained = current != null && categoryId.equals(current.getCategoryId());
            if (!retained && category.getIsVisible() == VisibleEnum.HIDDEN.getCode()) {
                throw new BusinessException(409, "不能选用隐藏分类");
            }
        }

        String cover = article.getCover();
        boolean retainedCover = current != null && Objects.equals(cover, current.getCover());
        if (cover != null && !retainedCover) {
            boolean coverValid = fileRecordService.hasImages(Map.of(UploadEnum.ARTICLE_COVER, cover));
            if (!coverValid) {
                throw new BusinessException(400, "文章封面无效");
            }
        }
        return article;
    }

    /**
     * 按提交顺序去重，隐藏标签只能保留原有关联
     *
     * @param articleId 文章 ID，新建时为空
     * @param tagIds    表单提交的标签 ID
     * @return 去重后的标签 ID
     * @throws BusinessException 标签不存在或新选了隐藏标签
     */
    private List<Long> validateTags(Long articleId, List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            return List.of();
        }
        List<Long> selectedIds = tagIds.stream().distinct().toList();
        List<Tag> tags = tagMapper.selectByIds(selectedIds);
        if (tags.size() != selectedIds.size()) {
            throw new BusinessException(404, MessageConstants.TAG_NOT_FOUND);
        }
        List<Long> hiddenIds = tags.stream()
                .filter(tag -> tag.getIsVisible() == VisibleEnum.HIDDEN.getCode())
                .map(Tag::getId)
                .toList();
        if (hiddenIds.isEmpty()) {
            return selectedIds;
        }
        if (articleId != null) {
            long retained = articleTagService.lambdaQuery()
                    .eq(ArticleTag::getArticleId, articleId)
                    .in(ArticleTag::getTagId, hiddenIds)
                    .count();
            if (retained == hiddenIds.size()) {
                return selectedIds;
            }
        }
        throw new BusinessException(409, "不能选用隐藏标签");
    }

    /**
     * 保留 Markdown 原文，另存过滤后的 HTML
     *
     * @param articleId 文章 ID
     * @param contentMd Markdown 原文
     * @return 两种格式的正文
     */
    private ArticleContent buildArticleContent(Long articleId, String contentMd) {
        return ArticleContent.builder()
                .articleId(articleId)
                .contentMd(contentMd)
                .contentHtml(MarkdownUtils.toHtml(contentMd))
                .build();
    }

    /**
     * 按去重后的顺序批量写入标签关联
     *
     * @param articleId 文章 ID
     * @param tagIds    标签 ID 列表
     */
    private void saveArticleTags(Long articleId, List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            return;
        }
        List<ArticleTag> articleTags = tagIds.stream()
                .map(tagId -> ArticleTag.builder()
                        .articleId(articleId)
                        .tagId(tagId)
                        .build())
                .toList();
        boolean saved = articleTagService.saveBatch(articleTags);
        if (!saved) {
            throw new BusinessException(500, "文章标签保存失败");
        }
    }
}
