package com.xuan.vo.discussion;

import lombok.Data;

import java.util.List;

/**
 * 后台对话，根节点单列，分页只计算回复。
 */
@Data
public class ConversationVO<T> {

    /**
     * 对话的根评论或根留言
     */
    private T root;

    /**
     * 当前回复页码，从 1 开始
     */
    private Integer page;

    /**
     * 每页最多返回的回复数
     */
    private Integer pageSize;

    /**
     * 各层回复总数，不含根节点
     */
    private Long total;

    /**
     * 回复总页数
     */
    private Long totalPages;

    /**
     * 当前页的各层回复，按时间和 ID 升序
     */
    private List<T> records;
}
