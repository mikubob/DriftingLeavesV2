package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 文章评论与回复
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ArticleComment extends BaseEntity {

    // 评论 ID
    private Long id;

    // 所属文章 ID
    private Long articleId;

    // 发表评论或回复的登录用户 ID
    private Long userId;

    // 所属主评论 ID，主评论为空
    private Long rootId;

    // 直接回复的目标 ID，主评论为空
    private Long replyId;

    // 评论内容
    private String content;

    // 审核状态，0 待审核，1 已通过，2 已驳回
    private Integer status;
}
