package com.xuan.service.discussion.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.service.discussion.IMessageThreadService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 审核、回复和投递通知共用的留言关系查询，不读取私密正文。
 */
@Service
@RequiredArgsConstructor
public class MessageThreadServiceImpl implements IMessageThreadService {

    private final MessageMapper messageMapper;

    /**
     * 根本身没有根引用，回复沿用会话根 ID。
     *
     * @param message 要定位的留言
     * @return 所属会话的根 ID
     */
    @Override
    public Long getRootId(BlogMessage message) {
        return message.getRootId() == null ? message.getMessageId() : message.getRootId();
    }

    /**
     * 只取涉及的会话，保留全部状态，便于核对未通过的祖先。
     *
     * @param messages 所选留言，空列表不查询数据库
     * @return 按时间和 ID 建立的父子索引
     */
    @Override
    public DiscussionTree<BlogMessage> loadThreads(List<BlogMessage> messages) {
        if (messages.isEmpty()) {
            return new DiscussionTree<>(List.of(), BlogMessage::getMessageId, BlogMessage::getParentId);
        }
        List<Long> rootIds = messages.stream().map(this::getRootId).distinct().toList();
        List<BlogMessage> nodes = messageMapper.selectList(new LambdaQueryWrapper<BlogMessage>()
                .select(BlogMessage::getMessageId, BlogMessage::getUserId, BlogMessage::getParentId,
                        BlogMessage::getRootId, BlogMessage::getStatus, BlogMessage::getIsSecret,
                        BlogMessage::getNotifyReply)
                .in(BlogMessage::getMessageId, rootIds)
                .or()
                .in(BlogMessage::getRootId, rootIds)
                .orderByAsc(BlogMessage::getCreateTime, BlogMessage::getMessageId));
        return new DiscussionTree<>(nodes, BlogMessage::getMessageId, BlogMessage::getParentId);
    }
}
