package xyz.xuan.pojo.vo.blog;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 留言与回复共用的发言信息
 */
@Data
public class GuestbookMessageContentVO {

    // 留言或回复 ID
    private Long id;

    // 发言人 ID
    private Long userId;

    // 发言人昵称
    private String nickname;

    // 头像地址，未设置或文件已删除时为空
    private String avatar;

    // 正文
    private String content;

    // 发表时间
    private LocalDateTime createTime;
}
