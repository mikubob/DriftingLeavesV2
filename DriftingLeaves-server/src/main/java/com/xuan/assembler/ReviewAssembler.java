package com.xuan.assembler;

import com.xuan.constant.SecurityConst;
import com.xuan.dto.ConversationQueryDTO;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.model.system.GrantRow;
import com.xuan.vo.discussion.ConversationVO;
import com.xuan.vo.discussion.ReplyTargetVO;
import com.xuan.vo.discussion.ReviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 组装评论和留言的会话分页、展示标记与回复摘要，展示标记不能用于操作鉴权。
 */
@Component
@RequiredArgsConstructor
public class ReviewAssembler {

    private final UserMapper userMapper;

    /**
     * 仅查询当前页涉及的发言人，同一账号可由不同角色分别授予入口和审核权限。
     *
     * @param reviews 当前页详情
     * @param reviewPermission 对应互动的审核权限码
     */
    public void fillReviews(List<? extends ReviewVO> reviews, String reviewPermission) {
        if (reviews.isEmpty()) {
            return;
        }

        // 1. 发布文章只要求拥有权限，站点管理员标记要求入口和审核都覆盖全站。
        List<Long> userIds = reviews.stream().map(review -> review.getAuthor().getUserId()).distinct().toList();
        Set<Long> authorIds = new HashSet<>();
        Set<Long> adminUserIds = new HashSet<>();
        Set<Long> reviewerIds = new HashSet<>();
        for (GrantRow grant : userMapper.listDiscussionGrants(userIds)) {
            if ("blog:article:publish".equals(grant.getPermissionCode())) {
                authorIds.add(grant.getUserId());
            }
            if ("ALL".equals(grant.getDataScope())) {
                if (SecurityConst.ADMIN_ACCESS.equals(grant.getPermissionCode())) {
                    adminUserIds.add(grant.getUserId());
                } else if (reviewPermission.equals(grant.getPermissionCode())) {
                    reviewerIds.add(grant.getUserId());
                }
            }
        }

        adminUserIds.retainAll(reviewerIds);

        // 2. 按账号回填展示标记，父项摘要按字符截断，保留完整的表情符号。
        for (ReviewVO review : reviews) {
            Long userId = review.getAuthor().getUserId();
            review.setSiteAuthor(authorIds.contains(userId));
            review.setSiteAdmin(adminUserIds.contains(userId));
            ReplyTargetVO target = review.getReplyTarget();
            if (target != null) {
                String content = target.getContent();
                if (content.codePointCount(0, content.length()) > 120) {
                    target.setContent(content.substring(0, content.offsetByCodePoints(0, 120)));
                }
            }
        }
    }

    /**
     * 用按时间和 ID 升序读取的关系定位目标，只加载根和当前页的详情。
     *
     * @param tree 已按时间和 ID 排序的发言关系
     * @param targetId 路径指定的发言 ID
     * @param rootId 对话根 ID
     * @param conversationQueryDTO 回复页码及条数
     * @param loadReviews 按 ID 批量读取当前范围内的详情
     * @param reviewId 从详情读取 ID
     * @param <V> 评论或留言详情
     * @return 根与回复分页，根不计入总数
     */
    public <V> ConversationVO<V> pageConversation(
            DiscussionTree<?> tree, Long targetId, Long rootId, ConversationQueryDTO conversationQueryDTO,
            Function<List<Long>, List<V>> loadReviews, Function<V, Long> reviewId) {
        // 1. 先核对整条父链，再定位同一个根下的回复。
        if (tree.findBranch(targetId, rootId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "对话不存在");
        }
        List<Long> replyIds = tree.getReplyIds(rootId);

        // 2. 首次打开按回复位置定位。显式请求超出末页时仍返回根。
        int pageSize = conversationQueryDTO.getPageSize();
        int page = conversationQueryDTO.getPage() == null
                ? Math.max(0, replyIds.indexOf(targetId)) / pageSize + 1 : conversationQueryDTO.getPage();
        int start = Math.min((page - 1) * pageSize, replyIds.size());
        List<Long> pageIds = replyIds.subList(start, Math.min(start + pageSize, replyIds.size()));
        List<Long> reviewIds = new ArrayList<>(pageIds);
        reviewIds.add(rootId);

        // 3. 详情查询的返回顺序不影响展示，按定位时的顺序组装。
        Map<Long, V> reviewsById = new HashMap<>();
        for (V review : loadReviews.apply(reviewIds)) {
            reviewsById.put(reviewId.apply(review), review);
        }
        if (!reviewsById.keySet().containsAll(reviewIds)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "对话不存在");
        }
        ConversationVO<V> conversation = new ConversationVO<>();
        conversation.setRoot(reviewsById.get(rootId));
        conversation.setPage(page);
        conversation.setPageSize(pageSize);
        conversation.setTotal((long) replyIds.size());
        conversation.setTotalPages((replyIds.size() + pageSize - 1L) / pageSize);
        conversation.setRecords(pageIds.stream().map(reviewsById::get).toList());
        return conversation;
    }
}
