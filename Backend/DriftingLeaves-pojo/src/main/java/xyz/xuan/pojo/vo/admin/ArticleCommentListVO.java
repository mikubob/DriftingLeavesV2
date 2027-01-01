package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台文章评论列表项
 */
@Data
public class ArticleCommentListVO {

    // 评论或回复 ID
    private Long id;

    // 所属文章 ID
    private Long articleId;

    // 文章标题
    private String articleTitle;

    // 发言人 ID
    private Long userId;

    // 发言人昵称
    private String nickname;

    // 所属主评论 ID，主评论为空
    private Long rootId;

    // 直接回复目标 ID，主评论为空
    private Long replyId;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 发表时间
    private LocalDateTime createTime;

    // 评论正文
    private String content;
}
