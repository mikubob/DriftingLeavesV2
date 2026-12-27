package com.xuan.vo.auth;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * <p>
 * 手机会话视图类 - 展示可管理的手机会话及有效时间，不返回登录凭据。
 * </p>
 */
@Data
@Builder
public class MobileSessionVO {

    /**
     * 仅用于指定要撤销的会话，不能用于登录
     */
    private String sessionId;

    /**
     * 本次手机登录的时间
     */
    private LocalDateTime authenticatedAt;

    /**
     * 本次会话的到期时间
     */
    private LocalDateTime expiresAt;
}
