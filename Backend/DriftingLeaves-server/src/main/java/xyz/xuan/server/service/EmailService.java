package xyz.xuan.server.service;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.enums.EmailCodePurpose;

import java.time.Duration;
import java.util.List;

/**
 * 验证码和订阅邮件服务，订阅通知在业务事务提交后投递
 */
public interface EmailService {

    /**
     * 向目标邮箱发送指定用途的验证码
     *
     * @param email    目标邮箱
     * @param purpose  验证码用途
     * @param code     六位数字验证码
     * @param validity 验证码有效期
     * @throws BusinessException 邮件发送失败
     */
    void sendVerificationCode(String email, EmailCodePurpose purpose, String code, Duration validity);

    /**
     * 文章首次公开提交后，异步分批向符合条件的订阅者发信
     *
     * @param articleId 首次公开的文章 ID
     */
    void sendArticleNotifications(Long articleId);

    /**
     * 事务提交后异步核对回复可见性和直接被回复人的投递资格
     *
     * @param replyIds 首次通过的回复 ID 列表
     */
    void sendArticleCommentReplies(List<Long> replyIds);

    /**
     * 向有权查看讨论的直接被回复人发送留言回复通知
     *
     * @param rootMessage   讨论所属的主留言
     * @param parentMessage 直接被回复的留言
     * @param replyMessage  已保存的管理员回复
     * @param nickname      回复人昵称
     * @throws BusinessException 邮件发送失败
     */
    void sendGuestbookReply(GuestbookMessage rootMessage, GuestbookMessage parentMessage,
                            GuestbookMessage replyMessage, String nickname);
}
