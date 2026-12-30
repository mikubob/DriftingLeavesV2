package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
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
@TableName("article_comment")
public class ArticleComment extends BaseEntity {

    // 评论 ID
    private Long id;

    // 所属文章 ID
    private Long articleId;

    // 发表评论或回复的登录用户 ID
    private Long userId;

    // 所属主评论 ID
    private Long rootId;

    // 直接回复的评论 ID
    private Long replyId;

    // 评论内容
    private String content;

    // 0 待审核，1 已通过，2 已驳回
    private Integer status;
}
