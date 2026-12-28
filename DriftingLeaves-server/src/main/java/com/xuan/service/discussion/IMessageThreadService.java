package com.xuan.service.discussion;

import com.xuan.entity.interaction.BlogMessage;
import com.xuan.model.discussion.DiscussionTree;

import java.util.List;

/**
 * 供留言审核、回复和异步通知核对会话关系。
 */
public interface IMessageThreadService {

    /**
     * 定位留言所属的会话根。
     *
     * @param message 根留言或任一级回复
     * @return 根留言取自身 ID，回复取根引用
     */
    Long getRootId(BlogMessage message);

    /**
     * 只查询关系和审核、通知所需字段，不读取私密正文。
     *
     * @param messages 已限定范围的目标留言
     * @return 按时间和 ID 排序的会话树，未选留言时返回空树
     */
    DiscussionTree<BlogMessage> loadThreads(List<BlogMessage> messages);
}
