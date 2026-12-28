package com.xuan.listener.discussion;

import com.xuan.event.discussion.MessageRepliedEvent;
import com.xuan.service.subscription.INotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 事务提交后才将已通过的留言回复交给异步通知服务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageNotificationListener {

    private final INotificationService notificationService;

    /**
     * 投递失败时保留已写入的留言，日志不包含回复内容。
     *
     * @param event 本次通过的回复清单
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageReplied(MessageRepliedEvent event) {
        try {
            notificationService.notifyMessageReplies(event.getReplyIds());
        } catch (RuntimeException ex) {
            log.warn("提交留言通知失败，数量={}", event.getReplyIds().size());
        }
    }
}
