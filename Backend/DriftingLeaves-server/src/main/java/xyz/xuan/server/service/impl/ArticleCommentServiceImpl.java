package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.ArticleCommentReplyDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.ArticleCommentQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleCommentDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.ReviewStatusEnum;
import xyz.xuan.pojo.vo.ArticleCommentResultVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentListVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentProgressVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentContentVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentReplyVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentVO;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.service.ArticleCommentService;
import xyz.xuan.server.service.ArticleReadService;
import xyz.xuan.server.service.EmailService;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.SiteSettingService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 按文章阅读范围和管理权限处理评论、审核和回复通知
 */
@Service
@RequiredArgsConstructor
public class ArticleCommentServiceImpl extends ServiceImpl<ArticleCommentMapper, ArticleComment>
        implements ArticleCommentService {

    private final ArticleCommentMapper articleCommentMapper;
    private final ArticleMapper articleMapper;
    private final ArticleReadService articleReadService;
    private final SiteSettingService siteSettingService;
    private final FileRecordService fileRecordService;
    private final EmailService emailService;

    /**
     * 按主评论分页，批量装配本页回复和发言人头像
     *
     * @param articleId 文章 ID
     * @param pageQuery 分页条件
     * @return 主评论分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public PageResult<ArticleCommentVO> getArticleCommentPage(Long articleId, PageQuery pageQuery) {
        articleReadService.checkArticleReadable(articleId);
        Page<ArticleCommentVO> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<ArticleCommentVO> comments = articleCommentMapper.selectRootPage(page, articleId);
        List<ArticleCommentVO> roots = comments.getRecords();
        if (roots.isEmpty()) {
            return PageResult.from(comments);
        }

        List<Long> rootIds = roots.stream().map(ArticleCommentVO::getId).toList();
        List<ArticleCommentReplyVO> replies = articleCommentMapper.selectReplies(articleId, rootIds);
        Map<Long, List<ArticleCommentReplyVO>> repliesByRoot = replies.stream()
                .collect(Collectors.groupingBy(ArticleCommentReplyVO::getRootId));
        for (ArticleCommentVO root : roots) {
            root.setReplies(repliesByRoot.getOrDefault(root.getId(), List.of()));
        }

        List<ArticleCommentContentVO> entries = Stream.<ArticleCommentContentVO>concat(roots.stream(), replies.stream())
                .toList();
        List<String> avatarKeys = entries.stream()
                .map(ArticleCommentContentVO::getAvatar)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, String> avatarUrls = fileRecordService.getImageUrls(avatarKeys);
        for (ArticleCommentContentVO entry : entries) {
            if (entry.getAvatar() != null) {
                entry.setAvatar(avatarUrls.get(entry.getAvatar()));
            }
        }
        return PageResult.from(comments);
    }

    /**
     * 博客发言只使用博客身份，回复目标必须属于当前文章
     *
     * @param articleId         文章 ID
     * @param articleCommentDTO 评论内容和直接目标
     * @return 新评论 ID 和审核状态
     */
    @Override
    @Transactional
    public ArticleCommentResultVO addArticleComment(Long articleId, ArticleCommentDTO articleCommentDTO) {
        Long userId = StpUtil.getLoginIdAsLong();
        Article article = articleReadService.getReadableArticle(articleId, userId);
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }

        ArticleComment parent = null;
        if (articleCommentDTO.getReplyId() != null) {
            parent = getReplyTarget(articleCommentDTO.getReplyId());
            if (!articleId.equals(parent.getArticleId())) {
                throw new BusinessException(404, "回复目标不存在");
            }
        }
        return saveComment(article, userId, parent, articleCommentDTO.getContent(), false);
    }

    /**
     * 后台管理回复免审，作者回复须核对文章归属
     *
     * @param id                     直接回复目标 ID
     * @param articleCommentReplyDTO 回复内容
     * @return 新回复 ID 和审核状态
     */
    @Override
    @Transactional
    public ArticleCommentResultVO replyArticleComment(Long id, ArticleCommentReplyDTO articleCommentReplyDTO) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        Long userId = admin.getLoginIdAsLong();
        ArticleComment parent = getReplyTarget(id);
        Article article = articleReadService.getReadableArticle(parent.getArticleId(), userId);
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        boolean canReplyAll = admin.hasPermission(AuthConstants.COMMENT_REPLY);
        if (!canReplyAll && !userId.equals(article.getAuthorId())) {
            throw new BusinessException(403, "无权回复他人文章下的评论");
        }
        return saveComment(article, userId, parent, articleCommentReplyDTO.getContent(), canReplyAll);
    }

    /**
     * 仅允许回复已通过且仍可见的评论或回复
     *
     * @param id 直接回复目标 ID
     * @return 目标及其所属讨论
     */
    private ArticleComment getReplyTarget(Long id) {
        ArticleComment parent = articleCommentMapper.selectVisibleComment(id);
        if (parent == null) {
            throw new BusinessException(404, "回复目标不存在");
        }
        return parent;
    }

    /**
     * 校验两个开放开关，由服务端确定所属讨论和初始审核状态
     *
     * @param article    可读文章
     * @param userId     发言人 ID
     * @param parent     直接回复目标，主评论为空
     * @param content    发言正文
     * @param adminReply 是否以后台管理身份回复
     * @return 发表结果
     */
    private ArticleCommentResultVO saveComment(Article article, Long userId, ArticleComment parent, String content,
                                               boolean adminReply) {
        SiteSetting site = siteSettingService.getCurrentSiteSetting();
        if (site.getCommentEnabled() != 1 || article.getAllowComment() != 1) {
            throw new BusinessException(403, "评论已关闭");
        }
        int status = ReviewStatusEnum.PENDING.getCode();
        if (adminReply || site.getCommentReview() == 0) {
            status = ReviewStatusEnum.APPROVED.getCode();
        }
        ArticleComment comment = ArticleComment.builder()
                .articleId(article.getId())
                .userId(userId)
                .content(content)
                .status(status)
                .build();
        if (parent != null) {
            comment.setReplyId(parent.getId());
            comment.setRootId(Objects.requireNonNullElse(parent.getRootId(), parent.getId()));
        }
        int inserted = articleCommentMapper.insert(comment);
        if (inserted != 1) {
            throw new BusinessException(500, "评论保存失败");
        }
        if (parent != null && status == ReviewStatusEnum.APPROVED.getCode()) {
            notifyAfterCommit(List.of(comment.getId()));
        }
        return new ArticleCommentResultVO(comment.getId(), status);
    }

    /**
     * 只有全站列表权限可按状态筛选，作者只查本人文章下已通过的记录
     *
     * @param articleCommentQueryDTO 分页和筛选条件
     * @return 评论和回复分页结果
     */
    @Override
    public PageResult<ArticleCommentListVO> getAdminCommentPage(ArticleCommentQueryDTO articleCommentQueryDTO) {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        boolean canListAll = admin.hasPermission(AuthConstants.COMMENT_LIST);
        Long authorId = null;
        if (!canListAll) {
            if (articleCommentQueryDTO.getStatus() != null) {
                throw new BusinessException(403, "无权按审核状态筛选评论");
            }
            authorId = admin.getLoginIdAsLong();
            if (articleCommentQueryDTO.getArticleId() != null) {
                checkArticleOwner(articleCommentQueryDTO.getArticleId(), authorId);
            }
        }
        Page<ArticleCommentListVO> page = new Page<>(articleCommentQueryDTO.getPageNum(),
                articleCommentQueryDTO.getPageSize());
        Page<ArticleCommentListVO> comments = articleCommentMapper.selectCommentPage(page, articleCommentQueryDTO,
                authorId);
        return PageResult.from(comments);
    }

    /**
     * 读取当前评论和所属讨论的主评论、直接目标正文
     *
     * @param id 评论 ID
     * @return 评论和上下文
     */
    @Override
    public ArticleCommentDetailVO getArticleCommentDetail(Long id) {
        ArticleCommentDetailVO detail = articleCommentMapper.selectCommentDetail(id);
        if (detail == null) {
            throw new BusinessException(404, "评论不存在");
        }
        return detail;
    }

    /**
     * 核对文章归属后，仅查询本人发出的各状态回复
     *
     * @param articleId 本人文章 ID
     * @param pageQuery 分页条件
     * @return 本人回复进度分页结果
     */
    @Override
    public PageResult<ArticleCommentProgressVO> getMyReplyPage(Long articleId, PageQuery pageQuery) {
        Long userId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        checkArticleOwner(articleId, userId);
        Page<ArticleComment> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<ArticleComment> replies = articleCommentMapper.selectPage(page, Wrappers.<ArticleComment>lambdaQuery()
                .select(ArticleComment::getId, ArticleComment::getArticleId, ArticleComment::getReplyId,
                        ArticleComment::getStatus, ArticleComment::getCreateTime)
                .eq(ArticleComment::getArticleId, articleId)
                .eq(ArticleComment::getUserId, userId)
                .isNotNull(ArticleComment::getReplyId)
                .orderByDesc(ArticleComment::getCreateTime, ArticleComment::getId));
        return new PageResult<>(replies.getTotal(),
                BeanUtil.copyToList(replies.getRecords(), ArticleCommentProgressVO.class));
    }

    /**
     * 限制作者只能指定自己的文章
     *
     * @param articleId 文章 ID
     * @param authorId  作者 ID
     */
    private void checkArticleOwner(Long articleId, Long authorId) {
        boolean owned = articleMapper.exists(Wrappers.<Article>lambdaQuery()
                .eq(Article::getId, articleId)
                .eq(Article::getAuthorId, authorId));
        if (!owned) {
            throw new BusinessException(403, "无权查询该文章下的评论");
        }
    }

    /**
     * 仅变更待审记录，命中数不足时整批回滚，成功后只通知本批回复
     *
     * @param ids 评论 ID 列表
     */
    @Override
    @Transactional
    public void approveArticleComments(List<Long> ids) {
        List<Long> uniqueIds = ids.stream().distinct().toList();
        int updated = articleCommentMapper.update(Wrappers.<ArticleComment>lambdaUpdate()
                .in(ArticleComment::getId, uniqueIds)
                .eq(ArticleComment::getStatus, ReviewStatusEnum.PENDING.getCode())
                .set(ArticleComment::getStatus, ReviewStatusEnum.APPROVED.getCode()));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(409, "存在已处理或不可审核的评论");
        }
        List<ArticleComment> replies = articleCommentMapper.selectList(Wrappers.<ArticleComment>lambdaQuery()
                .select(ArticleComment::getId)
                .in(ArticleComment::getId, uniqueIds)
                .isNotNull(ArticleComment::getReplyId));
        if (!replies.isEmpty()) {
            notifyAfterCommit(replies.stream().map(ArticleComment::getId).toList());
        }
    }

    /**
     * 仅在写入事务成功提交后投递回复通知
     *
     * @param replyIds 本次首次通过的回复 ID
     */
    private void notifyAfterCommit(List<Long> replyIds) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 提交后异步复核可见性和投递资格
             */
            @Override
            public void afterCommit() {
                emailService.sendArticleCommentReplies(replyIds);
            }
        });
    }

    /**
     * 合并所选分支，删除各级回复并保留其他分支
     *
     * @param ids 评论 ID 列表
     */
    @Override
    @Transactional
    public void deleteArticleComments(List<Long> ids) {
        List<Long> branchIds = articleCommentMapper.selectBranchIds(ids);
        if (!branchIds.isEmpty()) {
            articleCommentMapper.deleteByIds(branchIds);
        }
    }
}
