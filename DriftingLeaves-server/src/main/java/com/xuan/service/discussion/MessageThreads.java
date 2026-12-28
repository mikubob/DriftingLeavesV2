package com.xuan.service.discussion;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.mapper.interaction.MessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 审核、回复和投递通知共用的留言关系查询，不读取私密正文。
 */
@Component
@RequiredArgsConstructor
public class MessageThreads {

    private final MessageMapper messageMapper;

    /**
     * 根本身没有根引用，回复沿用会话根 ID。
     *
     * @param message 要定位的留言
     * @return 所属会话的根 ID
     */
    public static Long getRootId(BlogMessage message) {
        return message.getRootId() == null ? message.getMessageId() : message.getRootId();
    }

    /**
     * 只取涉及的会话，保留全部状态，便于核对未通过的祖先。
     *
     * @param messages 所选留言，至少一项
     * @return 按时间和 ID 建立的父子索引
     */
    public DiscussionTree<BlogMessage> loadThreads(List<BlogMessage> messages) {
        List<Long> rootIds = messages.stream().map(MessageThreads::getRootId).distinct().toList();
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
