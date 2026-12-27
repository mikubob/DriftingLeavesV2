package com.xuan.integration.mail;

import com.xuan.exception.AuthException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * SMTP 邮件投递，服务端受理后才通知业务层发送成功。
 */
@Component("smtpMailSender")
@RequiredArgsConstructor
public class MailSender {

    private final JavaMailSender javaMailSender;

    @Value("${spring.mail.host}")
    private String host;

    @Value("${app.mail-from}")
    private String from;

    /**
     * 发送纯文本邮件，不记录收件地址、正文或邮件服务器的原始异常。
     *
     * @param email 收件邮箱
     * @param subject 主题
     * @param text 正文
     * @throws AuthException 缺少发信配置或邮件服务器未能受理请求
     */
    public void send(String email, String subject, String text) {
        if (host.isBlank() || from.isBlank()) {
            throw AuthException.mailUnavailable();
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(text);
        try {
            javaMailSender.send(message);
        } catch (MailException ex) {
            throw AuthException.mailUnavailable();
        }
    }
}
