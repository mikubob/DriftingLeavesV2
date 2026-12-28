package com.xuan.service.discussion;

import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.vo.discussion.ConversationVO;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 在已限定范围的发言中定位整条父链、合并分支和计算回复页。
 */
public class DiscussionTree<T> {

    private final Map<Long, T> nodes = new LinkedHashMap<>();
    private final Map<Long, List<Long>> children = new HashMap<>();
    private final Function<T, Long> parentId;

    /**
     * 保留查询顺序建立父子索引，避免深层对话递归溢出。
     *
     * @param records 同一文章或留言会话内的节点
     * @param nodeId 读取节点 ID
     * @param parentId 读取直接父节点 ID
     */
    public DiscussionTree(List<T> records, Function<T, Long> nodeId, Function<T, Long> parentId) {
        this.parentId = parentId;
        for (T record : records) {
            Long id = nodeId.apply(record);
            nodes.put(id, record);
            children.computeIfAbsent(parentId.apply(record), key -> new ArrayList<>()).add(id);
        }
    }

    /**
     * 从目标逐层回溯到指定根，缺少父项、成环或根不符时不返回残缺对话。
     *
     * @param targetId 所选节点 ID
     * @param rootId 应到达的根 ID
     * @return 从目标到根的节点，包含两端
     */
    public List<T> getBranch(Long targetId, Long rootId) {
        // 1. 从目标沿父链向上找，遇到重复 ID 就停止，避免在环上反复查找。
        List<T> branch = new ArrayList<>();
        Set<Long> visitedIds = new HashSet<>();
        Long currentId = targetId;
        while (currentId != null && visitedIds.add(currentId)) {
            T node = nodes.get(currentId);
            if (node == null) {
                break;
            }
            branch.add(node);
            Long parentNodeId = parentId.apply(node);

            // 2. 只有指定的根已没有父项，才算找到了完整分支。
            if (parentNodeId == null && currentId.equals(rootId)) {
                return branch;
            }
            currentId = parentNodeId;
        }

        // 3. 父项缺失、成环和根不匹配都按对话不存在处理。
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "对话不存在");
    }

    /**
     * 沿满足条件的分支向下遍历，一旦父节点被隐藏，后代也不再进入结果。
     *
     * @param selectedIds 每条分支的起点
     * @param include 是否保留节点并继续访问其子项
     * @return 去重后的全部节点 ID
     */
    public Set<Long> collectBranches(Collection<Long> selectedIds, Predicate<T> include) {
        Set<Long> collectedIds = new HashSet<>();
        ArrayDeque<Long> pendingIds = new ArrayDeque<>(selectedIds);
        while (!pendingIds.isEmpty()) {
            Long id = pendingIds.removeFirst();
            T node = nodes.get(id);
            if (node != null && include.test(node) && collectedIds.add(id)) {
                pendingIds.addAll(children.getOrDefault(id, List.of()));
            }
        }
        return collectedIds;
    }

    /**
     * 用按时间和 ID 升序读取的关系定位目标，只加载根和当前页的详情。
     *
     * @param targetId 路径指定的发言 ID
     * @param rootId 对话根 ID
     * @param conversationQueryDTO 回复页码及条数
     * @param loadReviews 按 ID 批量读取当前范围内的详情
     * @param reviewId 从详情读取 ID
     * @param <V> 评论或留言详情
     * @return 根与回复分页，根不计入总数
     */
    public <V> ConversationVO<V> pageConversation(Long targetId, Long rootId, ConversationQueryDTO conversationQueryDTO,
                                                   Function<List<Long>, List<V>> loadReviews,
                                                   Function<V, Long> reviewId) {
        // 1. 只保留从同一个根能到达的节点，避免错误的根引用串入其他会话。
        getBranch(targetId, rootId);
        Set<Long> branchIds = collectBranches(List.of(rootId), node -> true);
        branchIds.remove(rootId);
        List<Long> replyIds = nodes.keySet().stream().filter(branchIds::contains).toList();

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
