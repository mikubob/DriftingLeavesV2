package com.xuan.service.discussion.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.discussion.AdminMessageQueryDTO;
import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.dto.discussion.MessageReplyDTO;
import com.xuan.entity.interaction.BlogMessage;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.discussion.DiscussionTree;
import com.xuan.service.discussion.IMessageService;
import com.xuan.service.discussion.MessageThreads;
import com.xuan.service.site.IConfigService;
import com.xuan.service.subscription.INotificationService;
import com.xuan.vo.discussion.ConversationVO;
import com.xuan.vo.discussion.OwnMessageVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 全站留言审核与后台回复，保留私密父链，提交后才发送通知。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements IMessageService {

    private static final String QUERY = "blog:message:query";
    private static final String REVIEW = "blog:message:review";
    private static final Pattern OS = Pattern.compile("Android|iPhone|iPad|Windows|Mac OS X|Linux");
    private static final Pattern BROWSER = Pattern.compile("Edg|Firefox|Chrome|Safari|okhttp");
    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().sanitizeUrls(true).build();
    private static final Safelist ALLOWED_HTML = Safelist.basic()
            .addTags("h1", "h2", "h3", "h4", "h5", "h6", "hr", "del")
            .removeProtocols("a", "href", "ftp", "mailto");

    private final SaTokenAuthorization saTokenAuthorization;
    private final MessageMapper messageMapper;
    private final MessageThreads messageThreads;
    private final ReviewDisplay reviewDisplay;
    private final IConfigService configService;
    private final INotificationService notificationService;
    private final IpRegionResolver ipRegionResolver;
    private final HttpServletRequest httpServletRequest;

    /**
     * 按创建时间左闭右开筛选留言，保留各层私密和审核信息。
     *
     * @param messageQueryDTO 留言筛选条件和分页参数
     * @return 最新留言在前的分页结果
     */
    @Override
    public Page<OwnMessageVO> pageMessages(AdminMessageQueryDTO messageQueryDTO) {
        // 1. 留言板没有文章归属，只有全站查询权才能查看。
        saTokenAuthorization.requireAdminAll(QUERY);
        if (messageQueryDTO.getBegin() != null && messageQueryDTO.getEnd() != null
                && !messageQueryDTO.getBegin().isBefore(messageQueryDTO.getEnd())) {
            throw new IllegalArgumentException("开始时间必须早于结束时间");
        }

        // 2. 只为当前页生成安全 HTML 和实时署名。
        Page<OwnMessageVO> page = new Page<>(messageQueryDTO.getPage(), messageQueryDTO.getPageSize());
        page.setRecords(messageMapper.selectMessageReviews(page, messageQueryDTO, null));
        fillMessageReviews(page.getRecords());
        return page;
    }

    /**
     * 按完整留言关系定位目标，根不占回复页名额。
     *
     * @param messageId 目标留言 ID
     * @param conversationQueryDTO 回复分页参数
     * @return 根留言及当前页回复
     */
    @Override
    @Transactional(readOnly = true)
    public ConversationVO<OwnMessageVO> getMessageConversation(
            Long messageId, ConversationQueryDTO conversationQueryDTO) {
        // 1. 核对全站查询权和目标，再读取所属会话的父子关系。
        saTokenAuthorization.requireAdminAll(QUERY);
        List<BlogMessage> targets = requireMessages(List.of(messageId));
        DiscussionTree<BlogMessage> tree = messageThreads.loadThreads(targets);

        // 2. 根和本页回复共用列表的署名与正文处理规则。
        return tree.pageConversation(messageId,
                MessageThreads.getRootId(targets.getFirst()), conversationQueryDTO, messageIds -> {
                    List<OwnMessageVO> reviews = messageMapper.selectMessageReviews(null, null, messageIds);
                    fillMessageReviews(reviews);
                    return reviews;
                }, OwnMessageVO::getMessageId);
    }

    /**
     * 按整批写入后的结果核对父链，父子同时通过时不依赖请求顺序。
     *
     * @param messageIds 所选留言 ID 列表
     * @param status 审核结果，1 通过、2 驳回
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchReviewMessages(List<Long> messageIds, Integer status) {
        // 1. 先查齐所选项。只有当前事务实际改为通过的回复才可能发信。
        checkReviewPermission();
        List<BlogMessage> messages = requireMessages(messageIds);
        List<Long> approvedReplyIds = new ArrayList<>();
        for (BlogMessage message : messages) {
            if (status.equals(message.getStatus())) {
                continue;
            }
            int changed = messageMapper.update(BlogMessage.builder().status(status).build(),
                    new LambdaUpdateWrapper<BlogMessage>()
                            .eq(BlogMessage::getMessageId, message.getMessageId())
                            .eq(BlogMessage::getStatus, message.getStatus()));
            if (changed == 1 && status == 1 && message.getParentId() != null) {
                approvedReplyIds.add(message.getMessageId());
            }
        }

        // 2. 并发删除或状态冲突都要回滚。通过时还要逐层检查未选中的祖先。
        DiscussionTree<BlogMessage> tree = messageThreads.loadThreads(messages);
        for (BlogMessage message : messages) {
            List<BlogMessage> branch = tree.getBranch(message.getMessageId(), MessageThreads.getRootId(message));
            if (!status.equals(branch.getFirst().getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "留言状态已变化");
            }
            if (status == 1) {
                checkApprovedBranch(branch);
            }
        }

        // 3. 整批校验通过后登记通知，事务回滚时不投递。
        scheduleReplyNotifications(approvedReplyIds);
    }

    /**
     * 同一分支只删除一次，保留未选中的祖先和同级留言。
     *
     * @param messageIds 所选留言 ID 列表
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeleteMessages(List<Long> messageIds) {
        // 1. 所有显式目标都存在时才展开分支。
        saTokenAuthorization.requireAdminAll("blog:message:moderate");
        List<BlogMessage> messages = requireMessages(messageIds);
        Set<Long> branchIds = messageThreads.loadThreads(messages).collectBranches(messageIds, message -> true);
        if (!branchIds.containsAll(messageIds) || messageMapper.deleteByIds(branchIds) != branchIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "留言不存在");
        }

        // 2. 不留下遍历期间新增的已提交回复，请管理端刷新后重试。
        if (messageMapper.exists(new LambdaQueryWrapper<BlogMessage>()
                .in(BlogMessage::getParentId, branchIds))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "留言分支已有新回复");
        }
    }

    /**
     * 以当前账号直接回复已通过的留言，沿用父链的私密范围。
     *
     * @param messageId 直接回复的留言 ID
     * @param messageReplyDTO 正文、格式和通知选择
     * @return 已通过的新留言
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OwnMessageVO replyMessage(Long messageId, MessageReplyDTO messageReplyDTO) {
        // 1. 后台无需答题，但不能绕过留言板关闭和父链审核限制。
        checkReviewPermission();
        if (configService.listSiteConfigs("message").stream()
                .noneMatch(config -> Boolean.TRUE.equals(config.getConfigValue().get("enabled")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "留言板已关闭");
        }
        List<BlogMessage> parents = requireMessages(List.of(messageId));
        Long rootId = MessageThreads.getRootId(parents.getFirst());
        List<BlogMessage> branch = messageThreads.loadThreads(parents).getBranch(messageId, rootId);
        checkApprovedBranch(branch);

        // 2. 保留直接父项，首个私密节点的作者仍是接收人。只保存概略位置和终端类型。
        String ip = ipRegionResolver.getClientIp(httpServletRequest);
        String agent = httpServletRequest.getHeader(HttpHeaders.USER_AGENT);
        BlogMessage reply = BlogMessage.builder()
                .userId(StpUtil.getLoginIdAsLong())
                .parentId(messageId)
                .rootId(rootId)
                .content(messageReplyDTO.getContent())
                .contentFormat(messageReplyDTO.getContentFormat())
                .notifyReply(messageReplyDTO.getNotifyReply())
                .isSecret(branch.stream().anyMatch(message -> message.getIsSecret() == 1) ? 1 : 0)
                .location(ipRegionResolver.getIpLocation(ip))
                .userAgentOs(getAgentName(agent, OS))
                .userAgentBrowser(getAgentName(agent, BROWSER))
                .status(1)
                .build();
        messageMapper.insert(reply);

        // 3. 写入后再核对一次父链，防止给已删除或已驳回的留言留下回复。
        checkApprovedBranch(messageThreads.loadThreads(parents).getBranch(reply.getMessageId(), rootId));
        List<Long> replyIds = List.of(reply.getMessageId());
        List<OwnMessageVO> reviews = messageMapper.selectMessageReviews(null, null, replyIds);
        fillMessageReviews(reviews);
        scheduleReplyNotifications(replyIds);
        return reviews.getFirst();
    }

    /**
     * 只提取已知的终端名称，不存储版本和完整请求头。
     *
     * @param agent 客户端声明的终端信息
     * @param pattern 操作系统或浏览器名称
     * @return 匹配的名称，无法识别时为空
     */
    private String getAgentName(String agent, Pattern pattern) {
        Matcher matcher = pattern.matcher(agent == null ? "" : agent);
        return matcher.find() ? matcher.group() : null;
    }

    /**
     * Android 审核和回复还要求全站查询权限。
     */
    private void checkReviewPermission() {
        if ("android".equals(StpUtil.getLoginDeviceType())) {
            saTokenAuthorization.requireAdminAll(QUERY, REVIEW);
        } else {
            saTokenAuthorization.requireAdminAll(REVIEW);
        }
    }

    /**
     * 核对所有目标并保留原状态，不加载无关正文。
     *
     * @param messageIds 所选留言 ID
     * @return 用于定位会话和条件更新的留言
     */
    private List<BlogMessage> requireMessages(List<Long> messageIds) {
        List<BlogMessage> messages = messageMapper.selectList(new LambdaQueryWrapper<BlogMessage>()
                .select(BlogMessage::getMessageId, BlogMessage::getParentId, BlogMessage::getRootId, BlogMessage::getStatus)
                .in(BlogMessage::getMessageId, messageIds)
                .orderByAsc(BlogMessage::getMessageId));
        if (messages.size() != messageIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "留言不存在");
        }
        return messages;
    }

    /**
     * 要回复或通过的留言不能隐藏在未通过的祖先下。
     *
     * @param branch 目标及所有祖先
     */
    private void checkApprovedBranch(List<BlogMessage> branch) {
        if (branch.stream().anyMatch(message -> message.getStatus() != 1)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先通过上级留言");
        }
    }

    /**
     * 补齐当前账号标记和安全 HTML，原文仅供有权管理留言的账号查看。
     *
     * @param reviews 待展示的留言
     */
    private void fillMessageReviews(List<OwnMessageVO> reviews) {
        // 1. 用发言人的当前权限生成展示标记，是否本人发言按本次会话判断。
        reviewDisplay.fillReviews(reviews, REVIEW);
        long userId = StpUtil.getLoginIdAsLong();
        for (OwnMessageVO review : reviews) {
            review.setIsOwn(review.getAuthor().getUserId() == userId);

            // 2. Markdown 渲染后清理标签，纯文本先转义再保留换行。
            if (review.getContentFormat() == 1) {
                String html = RENDERER.render(PARSER.parse(review.getContent()));
                review.setHtmlContent(Jsoup.clean(html, "", ALLOWED_HTML,
                        new Document.OutputSettings().prettyPrint(false)));
            } else {
                review.setHtmlContent(HtmlUtils.htmlEscape(review.getContent()).replace("\n", "<br>"));
            }
        }
    }

    /**
     * 只传递回复 ID，异步投递前重新核对已提交的分支和订阅。
     *
     * @param replyIds 本次实际通过的回复 ID
     */
    private void scheduleReplyNotifications(List<Long> replyIds) {
        if (replyIds.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 只通知已提交的回复，投递失败时保留已写入的留言。
             */
            @Override
            public void afterCommit() {
                try {
                    notificationService.notifyMessageReplies(replyIds);
                } catch (RuntimeException ex) {
                    log.warn("提交留言通知失败，数量={}", replyIds.size());
                }
            }
        });
    }
}
