package xyz.xuan.server.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.ArticleCommentNotification;
import xyz.xuan.pojo.dto.GuestbookMessageNotification;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleContent;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.ArticleStatusEnum;
import xyz.xuan.pojo.enums.ArticleVisibilityEnum;
import xyz.xuan.pojo.enums.EmailCodePurpose;
import xyz.xuan.pojo.enums.EmailTemplate;
import xyz.xuan.pojo.enums.SubscriptionNotification;
import xyz.xuan.pojo.enums.VisibleEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.admin.ArticleTagVO;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.CategoryMapper;
import xyz.xuan.server.mapper.GuestbookMessageMapper;
import xyz.xuan.server.mapper.SubscriptionMapper;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.ArticleReadService;
import xyz.xuan.server.service.EmailService;
import xyz.xuan.server.service.PermissionService;
import xyz.xuan.server.service.SiteSettingService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 使用站点当前资料生成并发送 HTML 邮件
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private static final DateTimeFormatter MAIL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final JavaMailSender mailSender;
    private final WebsiteProperties websiteProperties;
    private final SiteSettingService siteSettingService;
    private final SubscriptionMapper subscriptionMapper;
    private final ArticleMapper articleMapper;
    private final ArticleCommentMapper articleCommentMapper;
    private final GuestbookMessageMapper guestbookMessageMapper;
    private final PermissionService permissionService;
    private final ArticleReadService articleReadService;
    private final ArticleContentMapper articleContentMapper;
    private final CategoryMapper categoryMapper;

    @Value("${spring.mail.username}")
    private String sender;

    private Document cardTemplate;

    /**
     * 加载共用卡片，每封邮件单独填充副本
     *
     * @throws IOException 无法读取邮件模板
     */
    @PostConstruct
    void loadTemplate() throws IOException {
        ClassPathResource resource = new ClassPathResource("templates/monochrome-card.html");
        cardTemplate = Jsoup.parse(resource.getContentAsString(StandardCharsets.UTF_8));
        cardTemplate.outputSettings().prettyPrint(false);
    }

    /**
     * 按配置显示有效期，逐位填入验证码并保留前导零
     *
     * @param email    目标邮箱
     * @param purpose  验证码用途
     * @param code     六位数字验证码
     * @param validity 验证码有效期
     * @throws BusinessException 邮件发送失败
     */
    @Override
    public void sendVerificationCode(String email, EmailCodePurpose purpose, String code, Duration validity) {
        Document card = createCard(purpose.getTemplate(), null);
        long seconds = validity.toSeconds();
        String expiry = seconds + " 秒内有效";
        if (seconds % 60 == 0) {
            expiry = seconds / 60 + " 分钟内有效";
        }
        String title = purpose.getAction() + "验证码";
        card.expectFirst("#preview").text(title + "，" + expiry + "。请勿向他人透露验证码。");
        card.expectFirst("#code-title").text(title);
        card.expectFirst("#recipient").text(email);
        card.expectFirst("#expiry").text(expiry);
        card.expectFirst("#attempts").text("输错 " + EmailCodePurpose.MAX_ATTEMPTS + " 次失效");

        Element digits = card.expectFirst("#digits");
        Element cell = digits.expectFirst("td");
        cell.remove();
        for (char digit : code.toCharArray()) {
            Element digitCell = cell.clone();
            digitCell.expectFirst(".digit").text(String.valueOf(digit));
            digits.appendChild(digitCell);
        }
        sendEmail(email, card, null);
    }

    /**
     * 提交后读取仍公开的正文和可见分类、标签，按用户 ID 分批通知
     *
     * @param articleId 首次公开的文章 ID
     */
    @Async
    @Override
    public void sendArticleNotifications(Long articleId) {
        Article article = articleMapper.selectOne(Wrappers.<Article>lambdaQuery()
                .eq(Article::getId, articleId)
                .eq(Article::getStatus, ArticleStatusEnum.PUBLISHED.getCode())
                .eq(Article::getVisibility, ArticleVisibilityEnum.PUBLIC.getCode())
                .isNull(Article::getTrashTime)
                .isNotNull(Article::getFirstPublicTime));
        if (article == null) {
            return;
        }

        String categoryName = null;
        if (article.getCategoryId() != null) {
            Category category = categoryMapper.selectById(article.getCategoryId());
            if (category != null && category.getIsVisible() == VisibleEnum.VISIBLE.getCode()) {
                categoryName = category.getCategoryName();
            }
        }
        List<ArticleTagVO> tags = articleMapper.selectArticleTags(articleId);
        List<String> tagNames = tags.stream()
                .filter(tag -> tag.getIsVisible() == VisibleEnum.VISIBLE.getCode())
                .map(ArticleTagVO::getName)
                .toList();
        ArticleContent content = articleContentMapper.selectOne(Wrappers.<ArticleContent>lambdaQuery()
                .select(ArticleContent::getContentHtml)
                .eq(ArticleContent::getArticleId, articleId));
        if (content == null) {
            return;
        }
        String text = StrUtil.cleanBlank(Jsoup.parseBodyFragment(content.getContentHtml()).text());
        int wordCount = text.codePointCount(0, text.length());

        Long lastUserId = 0L;
        while (true) {
            List<Long> userIds = subscriptionMapper.selectArticleSubscriberIds(articleId, lastUserId);
            if (userIds.isEmpty()) {
                return;
            }
            for (Long userId : userIds) {
                try {
                    sendArticleNotification(userId, article, categoryName, tagNames, wordCount);
                } catch (BusinessException exception) {
                    log.warn("新文章通知发送失败，文章 ID {}，用户 ID {}", articleId, userId);
                }
            }
            lastUserId = userIds.getLast();
        }
    }

    /**
     * 复核新文章投递资格，按公开资料生成文章卡片
     *
     * @param userId       已核对首次公开时间的订阅用户 ID
     * @param article      当前仍公开可读的文章
     * @param categoryName 公开分类名，无分类时为空
     * @param tagNames     公开标签名列表
     * @param wordCount    文章正文字数
     * @throws BusinessException 邮件发送失败
     */
    private void sendArticleNotification(Long userId, Article article, String categoryName, List<String> tagNames,
                                         int wordCount) {
        SubscriptionNotification notification = SubscriptionNotification.ARTICLE;
        String email = subscriptionMapper.selectArticleNotificationEmail(article.getId(), userId);
        if (email == null) {
            return;
        }

        Document card = createCard(notification.getTemplate(), article.getTitle());
        card.expectFirst("#preview").text(article.getTitle());
        card.expectFirst("#category").text(StrUtil.blankToDefault(categoryName, "新文章"));
        card.expectFirst("#published").text(MAIL_TIME.format(article.getFirstPublicTime()));
        card.expectFirst("#article-title").text(article.getTitle());
        if (StrUtil.isBlank(article.getSummary())) {
            card.expectFirst("#summary").remove();
        } else {
            card.expectFirst("#summary").text(article.getSummary());
        }

        Element tags = card.expectFirst("#tags");
        Element tag = tags.expectFirst("span");
        tag.remove();
        for (String tagName : tagNames) {
            tags.appendChild(tag.clone().text("# " + tagName));
        }
        int minutes = Math.max(1, Math.ceilDiv(wordCount, 400));
        card.expectFirst("#reading").text(String.format(Locale.ROOT, "%,d 字 · 约 %d 分钟", wordCount, minutes));
        card.expectFirst("#action").text("阅读全文 →");
        sendEmail(email, card, "/article/" + article.getSlug());
    }

    /**
     * 提交后逐条复核回复和收件人，单封失败不影响其他回复
     *
     * @param replyIds 首次通过的回复 ID 列表
     */
    @Async
    @Override
    public void sendArticleCommentReplies(List<Long> replyIds) {
        for (Long replyId : replyIds) {
            try {
                sendArticleCommentReply(replyId);
            } catch (BusinessException exception) {
                log.warn("评论回复通知发送失败，回复 ID {}", replyId);
            }
        }
    }

    /**
     * 只向仍能阅读文章的直接被回复人发信，使用当前已验证的订阅邮箱
     *
     * @param replyId 回复 ID
     */
    private void sendArticleCommentReply(Long replyId) {
        ArticleCommentNotification reply = articleCommentMapper.selectReplyNotification(replyId);
        if (reply == null) {
            return;
        }
        Article article = articleReadService.getReadableArticle(reply.getArticleId(), reply.getRecipientId());
        if (article == null) {
            return;
        }
        SubscriptionNotification notification = SubscriptionNotification.COMMENT_REPLY;
        String email = subscriptionMapper.selectNotificationEmail(reply.getRecipientId(), notification);
        if (email == null) {
            return;
        }

        Document card = createCard(notification.getTemplate(), null);
        card.expectFirst("#preview").text(reply.getNickname() + " 回复了你在《" + article.getTitle() + "》中的评论。");
        card.expectFirst("#reply-title").text("评论收到新回复");
        card.expectFirst("#discussion").text(article.getTitle());
        card.expectFirst("#quote-label").text("原评论");
        if (article.getAuthorId().equals(reply.getUserId())) {
            card.expectFirst("#badge").text("作者");
        } else {
            card.expectFirst("#badge").remove();
        }
        fillConversation(card, reply.getNickname(), reply.getParentContent(), reply.getContent(), reply.getCreateTime());
        sendEmail(email, card, "/article/" + article.getSlug() + "#comments");
    }

    /**
     * 重新读取已通过的讨论，私密回复的收件人须仍是主留言人或有查看权限的管理员
     *
     * @param replyId 已提交的回复 ID
     */
    @Async
    @Override
    public void sendGuestbookReply(Long replyId) {
        GuestbookMessageNotification reply = guestbookMessageMapper.selectReplyNotification(replyId);
        if (reply == null) {
            return;
        }
        boolean publicThread = reply.getIsPrivate() == YesNoEnum.NO.getCode();
        if (!publicThread && !reply.getRootUserId().equals(reply.getRecipientId())) {
            boolean canReadPrivate = permissionService.canReadPrivateGuestbookMessages(reply.getRecipientId());
            if (!canReadPrivate) {
                return;
            }
        }
        SubscriptionNotification notification = SubscriptionNotification.GUESTBOOK_REPLY;
        String email = subscriptionMapper.selectNotificationEmail(reply.getRecipientId(), notification);
        if (email == null) {
            return;
        }

        Document card = createCard(notification.getTemplate(), null);
        card.expectFirst("#preview").text("你的留言收到新回复，请登录博客查看。");
        card.expectFirst("#reply-title").text("留言收到新回复");
        card.expectFirst("#discussion").text("留言板");
        if (publicThread) {
            card.expectFirst("#quote-label").text("原留言");
            card.expectFirst("#badge").text("管理员");
            fillConversation(card, reply.getNickname(), reply.getParentContent(), reply.getContent(),
                    reply.getCreateTime());
        } else {
            card.expectFirst("#conversation").remove();
        }
        try {
            sendEmail(email, card, "/guestbook");
        } catch (BusinessException exception) {
            log.warn("留言回复通知发送失败，回复 ID {}", replyId);
        }
    }

    /**
     * 填入可公开展示的原文和回复，用户内容只作为文本写入
     *
     * @param card       邮件卡片
     * @param nickname   回复人昵称
     * @param original   被回复的内容
     * @param reply      回复正文
     * @param createTime 回复时间
     */
    private void fillConversation(Document card, String nickname, String original, String reply,
                                  LocalDateTime createTime) {
        card.expectFirst("#private").remove();
        card.expectFirst("#quote").text(original);
        card.expectFirst("#nickname").text(nickname);
        card.expectFirst("#replied").text(MAIL_TIME.format(createTime));
        card.expectFirst("#response").text(reply);
    }

    /**
     * 读取最新站名和版权，只保留当前业务的正文区域
     *
     * @param template     业务邮件模板
     * @param articleTitle 新文章标题，其他邮件为空
     * @return 待填充的独立卡片
     */
    private Document createCard(EmailTemplate template, String articleTitle) {
        SiteSetting site = siteSettingService.getCurrentSiteSetting();
        String siteName = site.getSiteName();
        String subject = template.getSubject().formatted(siteName, articleTitle);
        Document card = cardTemplate.clone();
        card.title(subject.replaceAll("[\\r\\n]+", " "));
        card.select(".mail-body").not("#" + template.getBodyId()).remove();
        card.expectFirst("#site").text(siteName);
        card.expectFirst("#copyright").text(StrUtil.blankToDefault(site.getFooterCopyright(), "© " + siteName));
        return card;
    }

    /**
     * 使用博客基址生成站内链接，未配置时隐藏跳转入口
     *
     * @param email 收件地址
     * @param card  已填充的邮件卡片
     * @param path  通知跳转路径，验证码邮件为空
     * @throws BusinessException 邮件构建或发送失败
     */
    private void sendEmail(String email, Document card, String path) {
        if (websiteProperties.getBlog() != null) {
            String blog = StrUtil.removeSuffix(websiteProperties.getBlog().toString(), "/");
            card.expectFirst("#site").attr("href", blog + "/");
            if (path != null) {
                card.select("#action, #article-title, #discussion").attr("href", blog + path);
                card.expectFirst("#preferences").attr("href", blog + "/settings/subscription");
            }
        }
        if (path == null || websiteProperties.getBlog() == null) {
            card.select("#button, #preferences").remove();
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setValidateAddresses(true);
            helper.setFrom(sender);
            helper.setTo(email);
            helper.setSubject(card.title());
            helper.setText(card.outerHtml(), true);
            mailSender.send(message);
        } catch (MessagingException | MailException exception) {
            if (path == null) {
                throw new BusinessException(500, "验证码邮件发送失败");
            }
            throw new BusinessException(500, "订阅邮件发送失败");
        }
    }
}
