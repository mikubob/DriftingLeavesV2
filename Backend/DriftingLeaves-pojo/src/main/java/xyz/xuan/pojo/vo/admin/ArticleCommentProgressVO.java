package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 作者本人回复的审核进度
 */
@Data
public class ArticleCommentProgressVO {

    // 回复 ID
    private Long id;

    // 所属文章 ID
    private Long articleId;

    // 直接回复目标 ID
    private Long replyId;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 发表时间
    private LocalDateTime createTime;
}
