package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 博客主留言及其全部可见回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageVO extends DiscussionVO {

    // 是否私密，0 公开，1 私密
    private Integer isPrivate;
}
