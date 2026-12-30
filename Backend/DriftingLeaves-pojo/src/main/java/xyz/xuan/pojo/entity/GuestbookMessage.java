package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 留言板与管理员回复
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("guestbook_message")
public class GuestbookMessage extends BaseEntity {

    // 留言或回复 ID
    private Long id;

    // 留言人或回复管理员的用户 ID
    private Long userId;

    // 所属主留言 ID，主留言为空
    private Long rootId;

    // 直接回复的留言或回复 ID，主留言为空
    private Long replyId;

    // 留言或回复内容
    private String content;

    // 主留言 0 公开，1 私密，回复继承主留言
    private Integer isPrivate;

    // 0 待审核，1 已通过，2 已驳回
    private Integer status;
}
