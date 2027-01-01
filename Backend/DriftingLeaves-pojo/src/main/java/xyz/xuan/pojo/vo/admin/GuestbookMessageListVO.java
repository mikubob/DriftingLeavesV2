package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台留言列表项
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageListVO extends DiscussionListVO {

    // 主留言 0 公开，1 私密，回复为空
    private Integer isPrivate;
}
