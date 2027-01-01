package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 博客主留言及其全部可见回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageVO extends GuestbookMessageContentVO {

    // 是否私密，0 公开，1 私密
    private Integer isPrivate;

    // 各级回复，按发表时间和 ID 升序平铺
    private List<GuestbookMessageReplyVO> replies;
}
