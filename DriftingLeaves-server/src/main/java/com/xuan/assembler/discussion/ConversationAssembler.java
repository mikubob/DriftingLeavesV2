package com.xuan.assembler.discussion;

import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.vo.discussion.ConversationVO;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 在服务已限定的会话内定位回复页，按原顺序组装根和本页详情。
 */
public final class ConversationAssembler {

    private ConversationAssembler() {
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
    public static <V> ConversationVO<V> pageConversation(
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
