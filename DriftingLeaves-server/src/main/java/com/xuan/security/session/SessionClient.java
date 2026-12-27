package com.xuan.security.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 登录终端，对应 Sa-Token 设备类型、网页 Cookie 名和固定有效秒数。
 */
@Getter
@RequiredArgsConstructor
public enum SessionClient {

    BLOG("blog", "__Host-dl-blog-session", 3 * 86400),
    ADMIN("admin", "__Host-dl-admin-session", 7 * 86400),
    ANDROID("android", null, 7 * 86400);

    /**
     * Sa-Token 签发令牌时记录的设备类型。
     */
    private final String device;

    /**
     * 网页会话使用的 Cookie 名称，Android 通过 Bearer 传递令牌。
     */
    private final String cookieName;

    /**
     * 当前终端的会话有效期，单位为秒。
     */
    private final int expiresIn;

    /**
     * 只接受本站签发的三种终端。
     *
     * @param device Sa-Token 记录的设备类型
     * @return 对应的登录终端
     * @throws IllegalArgumentException 设备类型不属于本站支持的终端
     */
    public static SessionClient fromDevice(String device) {
        for (SessionClient client : values()) {
            if (client.device.equals(device)) {
                return client;
            }
        }
        throw new IllegalArgumentException("会话终端不合法");
    }
}
