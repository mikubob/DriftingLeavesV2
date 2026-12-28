package com.xuan.service.subscription.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.integration.mail.MailSender;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.mapper.subscription.SubscriptionMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.properties.SiteProperties;
import com.xuan.service.discussion.IMessageThreadService;
import com.xuan.service.subscription.INotificationService;
import com.xuan.utils.UrlUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 异步投递公开文章和留言回复通知，单个收件人失败不影响其余订阅。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements INotificationService {

    private final ArticleMapper articleMapper;
    private final MessageMapper messageMapper;
    private final IMessageThreadService messageThreadService;
    private final SubscriptionMapper subscriptionMapper;
    private final SiteProperties siteProperties;
    private final MailSender mailSender;
    private final Clock databaseClock;

    /**
     * 从已提交的数据重新核对文章及有效订阅，不记录邮箱和原始投递错误。
     *
     * @param articleId 首发时公开的文章 ID
     */
    @Async
    @Override
    public void notifyArticlePublished(Long articleId) {
        // 1. 排队期间已下架、转私密或回收时不再投递。
        BlogArticle article = articleMapper.selectOne(new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getArticleId, articleId)
                .isNull(BlogArticle::getDeletedAt)
                .eq(BlogArticle::getStatus, 1)
                .eq(BlogArticle::getVisibility, 1)
                .le(BlogArticle::getPublishTime, LocalDateTime.now(databaseClock)));
        if (article == null) {
            return;
        }

        // 2. 单独投递，收件人之间不可见。
        String articleUrl = UrlUtil.origin(siteProperties.getBlogBaseUrl())
                + siteProperties.prefix("blog") + "/articles/" + article.getSlug();
        for (String email : subscriptionMapper.selectRecipientEmails()) {
            try {
                mailSender.send(email, "博客有新文章", article.getTitle() + "\n" + articleUrl);
            } catch (RuntimeException ex) {
                log.warn("文章通知投递失败，文章 ID={}", articleId);
            }
        }
    }

    /**
     * 提交后按当前订阅和完整父链检查收件人，正文和署名均不进入邮件。
     *
     * @param replyIds 本次实际通过的回复 ID
     */
    @Async
    @Override
    public void notifyMessageReplies(List<Long> replyIds) {
        // 1. 任务排队期间可能已删除或驳回，不能只依赖审核时的结果。
        if (replyIds.isEmpty()) {
            return;
        }
        List<BlogMessage> replies = messageMapper.selectList(new LambdaQueryWrapper<BlogMessage>()
                .select(BlogMessage::getMessageId, BlogMessage::getRootId)
                .in(BlogMessage::getMessageId, replyIds)
                .isNotNull(BlogMessage::getParentId)
                .eq(BlogMessage::getStatus, 1));
        if (replies.isEmpty()) {
            return;
        }

        // 2. 分支失效或某封投递失败时继续处理其余回复。
        DiscussionTree<BlogMessage> tree = messageThreadService.loadThreads(replies);
        for (BlogMessage reply : replies) {
            try {
                List<BlogMessage> branch = tree.findBranch(reply.getMessageId(), reply.getRootId());
                if (branch.size() < 2) {
                    log.warn("留言通知未投递，回复 ID={}", reply.getMessageId());
                    continue;
                }
                BlogMessage parent = branch.get(1);
                Long userId = parent.getUserId();
                if (parent.getNotifyReply() != 1 || userId.equals(branch.getFirst().getUserId())
                        || !canReadBranch(branch, userId)) {
                    continue;
                }
                String email = subscriptionMapper.selectReplyRecipient(userId);
                if (email != null) {
                    mailSender.send(email, "留言有新回复", "您的留言收到新回复，请登录博客查看。");
                }
            } catch (RuntimeException ex) {
                log.warn("留言通知未投递，回复 ID={}", reply.getMessageId());
            }
        }
    }

    /**
     * 从根向下确定首个私密节点的接收人，逐层检查父留言作者能否查看。
     *
     * @param branch 从新回复到根的留言
     * @param userId 直接父留言作者 ID
     * @return 每层均已通过且有权阅读时为真
     */
    private boolean canReadBranch(List<BlogMessage> branch, Long userId) {
        Long recipientId = null;
        for (BlogMessage message : branch.reversed()) {
            if (message.getStatus() != 1) {
                return false;
            }
            if (recipientId == null && message.getIsSecret() == 1) {
                recipientId = message.getUserId();
            }
            if (recipientId != null && !userId.equals(recipientId) && !userId.equals(message.getUserId())) {
                return false;
            }
        }
        return true;
    }
}
