package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 各类邮件的完整主题和卡片正文
 */
@Getter
@AllArgsConstructor
public enum EmailTemplate {

    REGISTER("【%s】注册账号验证码", "verification"),
    RESET_PASSWORD("【%s】找回密码验证码", "verification"),
    BIND_EMAIL("【%s】绑定邮箱验证码", "verification"),
    ARTICLE("【%s】新文章发布：%s", "article"),
    COMMENT_REPLY("【%s】你的评论收到新回复", "reply"),
    GUESTBOOK_REPLY("【%s】你的留言收到新回复", "reply");

    // 首个占位符为当前网站名称，新文章主题另含文章标题
    private final String subject;

    // 黑白卡片模板中对应的正文区域 ID
    private final String bodyId;
}
