package xyz.xuan.server.service.impl;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import xyz.xuan.pojo.dto.GuestbookMessageNotification;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.SubscriptionNotification;
import xyz.xuan.server.mapper.GuestbookMessageMapper;
import xyz.xuan.server.mapper.SubscriptionMapper;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.PermissionService;
import xyz.xuan.server.service.SiteSettingService;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 使用内存邮件核对私密回复的收件资格和实际邮件内容
 */
@ExtendWith(MockitoExtension.class)
class GuestbookMessageEmailTest {

    @Mock
    private GuestbookMessageMapper guestbookMessageMapper;

    @Mock
    private PermissionService permissionService;

    @Mock
    private SubscriptionMapper subscriptionMapper;

    @Mock
    private SiteSettingService siteSettingService;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private WebsiteProperties websiteProperties;

    @InjectMocks
    private EmailServiceImpl emailService;

    /**
     * 直接被回复人失去私密查看权限或投递资格时，不改投主留言人
     */
    @Test
    void shouldRecheckPrivateRecipient() {
        GuestbookMessageNotification reply = new GuestbookMessageNotification();
        reply.setIsPrivate(1);
        reply.setRootUserId(8L);
        reply.setRecipientId(7L);
        when(guestbookMessageMapper.selectReplyNotification(3L)).thenReturn(reply);
        emailService.sendGuestbookReply(3L);
        verifyNoInteractions(subscriptionMapper, mailSender);

        when(permissionService.canReadPrivateGuestbookMessages(7L)).thenReturn(true);
        emailService.sendGuestbookReply(3L);
        verify(subscriptionMapper).selectNotificationEmail(7L, SubscriptionNotification.GUESTBOOK_REPLY);
        verifyNoInteractions(mailSender);
    }

    /**
     * 即使邮件资料带有私密正文，最终邮件也只提示登录查看
     *
     * @throws Exception 模板加载或内存邮件解析失败
     */
    @Test
    void shouldOmitPrivateConversation() throws Exception {
        GuestbookMessageNotification reply = new GuestbookMessageNotification();
        reply.setIsPrivate(1);
        reply.setRootUserId(8L);
        reply.setRecipientId(8L);
        reply.setContent("回复内容");
        reply.setParentContent("私人问题");
        reply.setNickname("回复人姓名");
        when(guestbookMessageMapper.selectReplyNotification(3L)).thenReturn(reply);
        when(subscriptionMapper.selectNotificationEmail(8L, SubscriptionNotification.GUESTBOOK_REPLY))
                .thenReturn("reader@example.invalid");
        SiteSetting site = new SiteSetting();
        site.setSiteName("测试博客");
        when(siteSettingService.getCurrentSiteSetting()).thenReturn(site);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        ReflectionTestUtils.setField(emailService, "sender", "blog@example.invalid");
        emailService.loadTemplate();

        emailService.sendGuestbookReply(3L);
        verify(mailSender).send(message);
        String html = (String) message.getContent();
        assertThat(html).contains("请登录博客查看回复").doesNotContain("回复内容", "私人问题", "回复人姓名");
    }
}
