package com.xuan.assembler.discussion;

import com.xuan.mapper.system.UserMapper;
import com.xuan.model.system.GrantRow;
import com.xuan.security.SecurityConst;
import com.xuan.vo.discussion.ReplyTargetVO;
import com.xuan.vo.discussion.ReviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 组装评论和留言的展示标记与直接回复摘要，不能用于操作鉴权。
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
}
