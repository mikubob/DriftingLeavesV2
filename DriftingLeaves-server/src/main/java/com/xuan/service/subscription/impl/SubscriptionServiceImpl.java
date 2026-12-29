package com.xuan.service.subscription.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.config.properties.SiteProperties;
import com.xuan.dto.SubscriptionQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.entity.subscription.BlogRssSubscription;
import com.xuan.integration.MailSender;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.mapper.subscription.SubscriptionMapper;
import com.xuan.model.discussion.DiscussionTree;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.discussion.IMessageService;
import com.xuan.service.subscription.ISubscriptionService;
import com.xuan.utils.EmailUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.subscription.SubscriptionRowVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订阅管理以及文章发布、留言回复的异步通知。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionServiceImpl implements ISubscriptionService {

    private final ArticleMapper articleMapper;
    private final MessageMapper messageMapper;
    private final IMessageService messageService;
    private final SiteProperties siteProperties;
    private final MailSender mailSender;
    private final SubscriptionMapper subscriptionMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final Clock databaseClock;

    @Override
    public IPage<SubscriptionRowVO> pageSubscriptions(SubscriptionQueryDTO subscriptionQueryDTO) {
        // 1. 核对全站权限，再按账号邮箱的规则处理搜索词。
        saTokenAuthorization.requireAdminAll("blog:rss:query");
        String email = EmailUtil.normalize(subscriptionQueryDTO.getEmail());
        if (email != null && email.isEmpty()) {
            throw new IllegalArgumentException("请输入邮箱关键词");
        }

        // 2. 邮箱按字面匹配，查询单条订阅时也沿用分页结构。
        Long subscriptionId = subscriptionQueryDTO.getId();
        Long userId = subscriptionQueryDTO.getUserId();
        Integer status = subscriptionQueryDTO.getStatus();
        Page<BlogRssSubscription> page = subscriptionMapper.selectPage(
                new Page<>(subscriptionQueryDTO.getPage(), subscriptionQueryDTO.getPageSize()),
                new LambdaQueryWrapper<BlogRssSubscription>()
                    .eq(subscriptionId != null, BlogRssSubscription::getSubscriptionId, subscriptionId)
                    .eq(userId != null, BlogRssSubscription::getUserId, userId)
                    .eq(status != null, BlogRssSubscription::getStatus, status)
                    .like(email != null, BlogRssSubscription::getEmail, LikeUtil.escape(email))
                    .orderByDesc(BlogRssSubscription::getSubscriptionId));
        return page.convert(subscription -> BeanUtil.copyProperties(subscription, SubscriptionRowVO.class));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSubscriptionStatus(List<Long> subscriptionIds, Integer status) {
        // 1. 退订也要保留已验证时间，未验证的申请不能借退订再激活。
        saTokenAuthorization.requireAdminAll("blog:rss:update");
        requireSubscriptions(subscriptionIds);
        boolean activate = status == 1;
        if (activate && subscriptionMapper.countEligibleSubscriptions(subscriptionIds) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请核对账号、邮箱和验证状态");
        }

        // 2. 原值重试不改时间。换绑并发清除了验证时间时不能重新激活。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        subscriptionMapper.update(new BlogRssSubscription(), new LambdaUpdateWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)
                .ne(BlogRssSubscription::getStatus, status)
                .isNotNull(activate, BlogRssSubscription::getVerifiedAt)
                .set(BlogRssSubscription::getStatus, status)
                .set(activate, BlogRssSubscription::getSubscribeTime, now)
                .set(BlogRssSubscription::getUnsubscribeTime, activate ? null : now));

        // 3. 重查整批，缺项或申请已失效时回滚其他记录。
        long matched = subscriptionMapper.selectCount(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)
                .eq(BlogRssSubscription::getStatus, status));
        if (matched != subscriptionIds.size()
                || activate && subscriptionMapper.countEligibleSubscriptions(subscriptionIds) != subscriptionIds.size()) {
            requireSubscriptions(subscriptionIds);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "订阅状态已变化");
        }
    }

    @Override
    @Transactional
    public void batchDeleteSubscriptions(List<Long> subscriptionIds) {
        saTokenAuthorization.requireAdminAll("blog:rss:delete");

        if (subscriptionIds.isEmpty() || subscriptionMapper.deleteByIds(subscriptionIds) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订阅不存在");
        }
    }

    /**
     * 拒绝不完整的目标集合。
     *
     * @param subscriptionIds 订阅 ID 列表
     */
    private void requireSubscriptions(List<Long> subscriptionIds) {
        if (subscriptionIds.isEmpty() || subscriptionMapper.selectCount(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订阅不存在");
        }
    }

    @Async
    @Override
    public void notifyArticlePublished(Long articleId) {
        // 1. 排队期间已下架、转私密或回收时不再投递。
        BlogArticle article = articleMapper.selectOne(ArticleMapper.publicArticles(LocalDateTime.now(databaseClock))
                .eq(BlogArticle::getArticleId, articleId));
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
        DiscussionTree<BlogMessage> tree = messageService.loadMessageThreads(replies);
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
