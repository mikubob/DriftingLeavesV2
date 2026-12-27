package com.xuan.vo.auth;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台查看的手机会话摘要，不包含登录凭据。
 */
@Data
@Builder
public class MobileSessionVO {

    /** 仅用于指定要撤销的会话，不能用于登录。 */
    private String sessionId;

    /** 本次手机登录的时间。 */
    private LocalDateTime authenticatedAt;

    /** 本次会话的到期时间。 */
    private LocalDateTime expiresAt;
}
