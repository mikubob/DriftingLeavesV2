package com.xuan.service.discussion.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.assembler.discussion.ConversationAssembler;
import com.xuan.assembler.discussion.ReviewAssembler;
import com.xuan.dto.discussion.AdminCommentQueryDTO;
import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.interaction.BlogComment;
import com.xuan.event.article.ArticleChangedEvent;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.interaction.CommentMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.discussion.ICommentService;
import com.xuan.vo.discussion.CommentReviewVO;
import com.xuan.vo.discussion.ConversationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 按文章作者管理评论，按整条父链维护可见评论数。
 */
@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements ICommentService {

    private static final String QUERY = "blog:comment:query";
    private static final String REVIEW = "blog:comment:review";

    private final SaTokenAuthorization saTokenAuthorization;
    private final CommentMapper commentMapper;
    private final ArticleMapper articleMapper;
    private final ReviewAssembler reviewAssembler;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 先按文章作者和筛选条件分页，再批量补齐发言人的展示权限。
     *
     * @param commentQueryDTO 评论筛选条件和分页参数
     * @return 包含各层回复的评论分页
     */
    @Override
    public Page<CommentReviewVO> pageComments(AdminCommentQueryDTO commentQueryDTO) {
        // 1. 先按文章归属限制分页范围，避免总数包含无权查看的评论。
        Long authorId = getAllowedAuthorId(QUERY);
        Page<CommentReviewVO> page = new Page<>(commentQueryDTO.getPage(), commentQueryDTO.getPageSize());
        page.setRecords(commentMapper.selectCommentReviews(page, commentQueryDTO, null, authorId));

        // 2. 仅为当前页的发言人查询展示权限。
        reviewAssembler.fillReviews(page.getRecords(), REVIEW);
        return page;
    }

    /**
     * 先核对目标的归属，再在同一文章内定位根和全部回复。
     *
     * @param commentId 要定位的评论 ID
     * @param conversationQueryDTO 回复分页参数
     * @return 根评论和按时间、ID 升序排列的回复页
     */
    @Override
    @Transactional(readOnly = true)
    public ConversationVO<CommentReviewVO> getCommentConversation(
            Long commentId, ConversationQueryDTO conversationQueryDTO) {
        // 1. 根引用不能代替文章归属判断。
        Long authorId = getAllowedAuthorId(QUERY);
        BlogComment target = requireComments(List.of(commentId), authorId).getFirst();
        Long rootId = target.getRootId() == null ? commentId : target.getRootId();
        List<BlogComment> nodes = commentMapper.selectList(new LambdaQueryWrapper<BlogComment>()
                .select(BlogComment::getCommentId, BlogComment::getParentId)
                .eq(BlogComment::getArticleId, target.getArticleId())
                .and(query -> query
                        .eq(BlogComment::getCommentId, rootId)
                        .or()
                        .eq(BlogComment::getRootId, rootId))
                .orderByAsc(BlogComment::getCreateTime, BlogComment::getCommentId));

        // 2. 只对根和本页记录查询正文、署名及直接回复对象。
        DiscussionTree<BlogComment> tree = new DiscussionTree<>(nodes,
                BlogComment::getCommentId, BlogComment::getParentId);
        return ConversationAssembler.pageConversation(tree, commentId, rootId, conversationQueryDTO, commentIds -> {
            List<CommentReviewVO> reviews = commentMapper.selectCommentReviews(null, null, commentIds, authorId);
            reviewAssembler.fillReviews(reviews, REVIEW);
            return reviews;
        }, CommentReviewVO::getCommentId);
    }

    /**
     * 只更新所选评论。父项未通过时，已通过的回复仍不计入文章评论数。
     *
     * @param commentIds 所选评论 ID 列表
     * @param status 目标状态，1 通过、2 驳回
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchReviewComments(List<Long> commentIds, Integer status) {
        // 1. 移动审核还要有查询权，按两项权限允许的文章交集核对整批。
        Long authorId = "android".equals(StpUtil.getLoginDeviceType())
                ? getAllowedAuthorId(QUERY, REVIEW) : getAllowedAuthorId(REVIEW);
        List<BlogComment> comments = requireComments(commentIds, authorId);

        // 2. 条件更新不能覆盖并发审核的结果。相同状态重试不改时间。
        Set<Long> changedArticleIds = new TreeSet<>();
        for (BlogComment comment : comments) {
            if (!status.equals(comment.getStatus())) {
                int changed = commentMapper.update(BlogComment.builder().status(status).build(),
                        new LambdaUpdateWrapper<BlogComment>()
                                .eq(BlogComment::getCommentId, comment.getCommentId())
                                .eq(BlogComment::getArticleId, comment.getArticleId())
                                .eq(BlogComment::getStatus, comment.getStatus()));
                if (changed == 1) {
                    changedArticleIds.add(comment.getArticleId());
                }
            }
        }
        if (requireComments(commentIds, authorId).stream().anyMatch(comment -> !status.equals(comment.getStatus()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "评论状态已变化");
        }

        // 3. 按文章合并本批变更，再根据完整父链刷新可见评论数。
        for (Long articleId : changedArticleIds) {
            refreshCommentCount(articleId, authorId);
        }
        if (!changedArticleIds.isEmpty()) {
            eventPublisher.publishEvent(new ArticleChangedEvent(List.of()));
        }
    }

    /**
     * 按文章合并重叠的评论分支，保留祖先和同级评论。
     *
     * @param commentIds 所选评论 ID 列表
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeleteComments(List<Long> commentIds) {
        // 1. 先核对全部目标，再逐篇处理，避免删除跨文章引用的记录。
        Long authorId = getAllowedAuthorId("blog:comment:moderate");
        Map<Long, List<Long>> commentIdsByArticle = requireComments(commentIds, authorId).stream()
                .collect(Collectors.groupingBy(BlogComment::getArticleId,
                        Collectors.mapping(BlogComment::getCommentId, Collectors.toList())));

        // 2. 父子同时选中也只删除一次。期间少了任何一条，整批回滚。
        for (Long articleId : commentIdsByArticle.keySet().stream().sorted().toList()) {
            List<BlogComment> nodes = listCommentNodes(articleId);
            DiscussionTree<BlogComment> tree = new DiscussionTree<>(nodes,
                    BlogComment::getCommentId, BlogComment::getParentId);
            Set<Long> branchIds = tree.collectBranches(commentIdsByArticle.get(articleId), comment -> true);
            if (!branchIds.containsAll(commentIdsByArticle.get(articleId))
                    || commentMapper.delete(new LambdaQueryWrapper<BlogComment>()
                            .eq(BlogComment::getArticleId, articleId)
                            .in(BlogComment::getCommentId, branchIds)) != branchIds.size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "评论不存在");
            }
            refreshCommentCount(articleId, authorId);
        }
        eventPublisher.publishEvent(new ArticleChangedEvent(List.of()));
    }

    /**
     * 后台入口和操作中任一项只限本人时，按文章作者过滤。
     *
     * @param permissions 当前操作所需的权限码
     * @return 本人账号 ID，全部范围返回空
     */
    private Long getAllowedAuthorId(String... permissions) {
        return saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permissions) == DataScope.SELF
                ? StpUtil.getLoginIdAsLong() : null;
    }

    /**
     * 在当前范围内核齐全部目标，不区分无权和不存在。
     *
     * @param commentIds 所选评论 ID
     * @param authorId 允许的文章作者，全部范围为空
     * @return 文章归属和原审核状态
     */
    private List<BlogComment> requireComments(List<Long> commentIds, Long authorId) {
        List<BlogComment> comments = commentMapper.selectScopedComments(commentIds, authorId);
        if (comments.size() != commentIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "评论不存在");
        }
        return comments;
    }

    /**
     * 只查构建文章评论树需要的关系和状态。
     *
     * @param articleId 所属文章 ID
     * @return 文章内全部评论节点
     */
    private List<BlogComment> listCommentNodes(Long articleId) {
        return commentMapper.selectList(new LambdaQueryWrapper<BlogComment>()
                .select(BlogComment::getCommentId, BlogComment::getParentId, BlogComment::getStatus)
                .eq(BlogComment::getArticleId, articleId));
    }

    /**
     * 按可见根和后代重算。并发写入文章计数时，再核对当前已提交的分支。
     *
     * @param articleId 受影响的文章 ID
     * @param authorId 允许的文章作者，全部范围为空
     */
    private void refreshCommentCount(Long articleId, Long authorId) {
        // 1. 从已通过的根开始，遇到未通过的节点就停止向下计数。
        BigInteger visibleCommentCount = countVisibleComments(articleId);
        int affected = articleMapper.update(new LambdaUpdateWrapper<BlogArticle>()
                .eq(BlogArticle::getArticleId, articleId)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                .set(BlogArticle::getCommentCount, visibleCommentCount));

        // 2. 原值写回可能影响零行，仍要确认文章存在且在范围内。
        if (affected == 0 && !articleMapper.exists(new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getArticleId, articleId)
                .eq(authorId != null, BlogArticle::getAuthorId, authorId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在");
        }

        // 3. 另一批审核可能在首次统计后提交，避免用旧快照覆盖其结果。
        BigInteger latestVisibleCommentCount = countVisibleComments(articleId);
        if (!visibleCommentCount.equals(latestVisibleCommentCount)) {
            articleMapper.update(new LambdaUpdateWrapper<BlogArticle>()
                    .eq(BlogArticle::getArticleId, articleId)
                    .eq(authorId != null, BlogArticle::getAuthorId, authorId)
                    .set(BlogArticle::getCommentCount, latestVisibleCommentCount));
        }
    }

    /**
     * 统计整条父链均已通过的评论。
     *
     * @param articleId 所属文章 ID
     * @return 可见根和各层可见回复总数
     */
    private BigInteger countVisibleComments(Long articleId) {
        List<BlogComment> nodes = listCommentNodes(articleId);
        List<Long> rootIds = nodes.stream()
                .filter(comment -> comment.getParentId() == null)
                .map(BlogComment::getCommentId)
                .toList();
        DiscussionTree<BlogComment> tree = new DiscussionTree<>(nodes,
                BlogComment::getCommentId, BlogComment::getParentId);
        return BigInteger.valueOf(tree.collectBranches(rootIds, comment -> comment.getStatus() == 1).size());
    }
}
