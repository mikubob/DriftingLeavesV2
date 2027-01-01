package xyz.xuan.server.service;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.enums.EmailCodePurpose;

import java.time.Duration;
import java.util.List;

/**
 * 验证码和订阅邮件服务。订阅通知由业务在事务提交并核对内容可见性后调用。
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
     * 向首次公开时已订阅的用户发送新文章通知
     *
     * @param userId       已核对首次公开时间的订阅用户 ID
     * @param article      当前仍公开可读的文章
     * @param categoryName 公开分类名，无分类时为空
     * @param tagNames     公开标签名列表
     * @param wordCount    文章正文字数
     * @throws BusinessException 邮件发送失败
     */
    void sendArticleNotification(Long userId, Article article, String categoryName, List<String> tagNames,
                                 int wordCount);

    /**
     * 向仍有阅读权限的直接被回复人发送评论回复通知
     *
     * @param article       收件人可读的文章
     * @param parentComment 直接被回复的评论
     * @param replyComment  已通过的回复
     * @param nickname      回复人昵称
     * @throws BusinessException 邮件发送失败
     */
    void sendArticleCommentReply(Article article, ArticleComment parentComment, ArticleComment replyComment,
                                 String nickname);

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
