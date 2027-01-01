package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 评论、留言及回复的发表结果
 */
@Data
@AllArgsConstructor
public class DiscussionResultVO {

    // 新发言 ID
    private Long id;

    // 审核状态，0 待审核，1 已通过
    private Integer status;
}
