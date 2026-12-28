package com.xuan.model.discussion;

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
 * 在已限定范围的发言中定位整条父链、合并分支和筛选有序回复。
 */
public class DiscussionTree<T> {

    /** 按查询顺序保存节点，便于按时间定位回复。 */
    private final Map<Long, T> nodes = new LinkedHashMap<>();

    /** 父节点到直接子节点的索引，根节点的父 ID 为空。 */
    private final Map<Long, List<Long>> children = new HashMap<>();

    /** 读取评论或留言的直接父节点 ID。 */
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
     * @return 从目标到根的节点，包含两端。父链不完整或根不符时返回空列表
     */
    public List<T> findBranch(Long targetId, Long rootId) {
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
        return List.of();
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
     * 按原查询顺序返回从根可达的回复，忽略根引用相同但父链断开的节点。
     *
     * @param rootId 已核对父链的会话根 ID
     * @return 不含根的回复 ID 列表
     */
    public List<Long> getReplyIds(Long rootId) {
        Set<Long> branchIds = collectBranches(List.of(rootId), node -> true);
        branchIds.remove(rootId);
        return nodes.keySet().stream().filter(branchIds::contains).toList();
    }
}
