package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台留言及上下文
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageDetailVO extends GuestbookMessageListVO {

    // 主留言正文，当前为主留言时为空
    private String rootContent;

    // 直接回复目标正文，当前为主留言时为空
    private String replyContent;

    // 所属讨论是否私密，0 公开，1 私密
    private Integer privateThread;
}
