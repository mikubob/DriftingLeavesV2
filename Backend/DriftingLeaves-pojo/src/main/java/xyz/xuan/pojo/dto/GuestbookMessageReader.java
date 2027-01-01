package xyz.xuan.pojo.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 服务端按读者身份和有效授权确定的留言阅读范围
 */
@Getter
@RequiredArgsConstructor
public class GuestbookMessageReader {

    // 读者 ID，匿名时为空
    private final Long userId;

    // 是否有权阅读他人的私密留言
    private final boolean privateAccess;
}
