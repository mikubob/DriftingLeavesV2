package com.xuan.constant;

/**
 * 在线连接在 WebSocket 与 Redis 中共用同一过期时间。
 */
public final class OnlineConstants {

    /** 心跳超时时间，单位为毫秒。 */
    public static final long HEARTBEAT_TIMEOUT = 75_000L;

    private OnlineConstants() {
    }
}
