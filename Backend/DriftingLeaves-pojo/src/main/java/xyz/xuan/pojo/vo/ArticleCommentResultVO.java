package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 文章评论或回复的发表结果
 */
@Data
@AllArgsConstructor
public class ArticleCommentResultVO {

    // 新评论或回复 ID
    private Long id;

    // 审核状态，0 待审核，1 已通过
    private Integer status;
}
