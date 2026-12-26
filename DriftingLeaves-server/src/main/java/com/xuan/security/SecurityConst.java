package com.xuan.security;

import java.util.List;
import java.util.Set;

/**
 * 鉴权路径及固定权限码。Spring MVC 匹配时已去掉应用前缀 /api。
 */
public final class SecurityConst {

    private SecurityConst() {
    }

    /** 后台管理接口，除了登录还需要后台入口权限。 */
    public static final String ADMIN_PATH = "/admin/**";

    /** 取图、发码和登录使用新凭据，不校验旧会话。 */
    public static final List<String> PUBLIC_AUTH_PATHS = List.of(
            "/auth/captcha", "/auth/email-codes", "/auth/login");

    /** 用户失去后台权限后仍可退出当前会话。 */
    public static final String LOGOUT_PATH = "/auth/logout";

    /** 对应 sys_permission 表中的后台入口权限码。 */
    public static final String ADMIN_ACCESS = "admin:access";

    /** 建表脚本预置的权限码，仅用于删除保护，不代表任何账号已获授权。 */
    public static final Set<String> FIXED_PERMISSIONS = Set.of(
            ADMIN_ACCESS, "blog:article:query", "blog:article:create",
            "blog:article:update", "blog:article:delete", "blog:article:publish",
            "blog:article:restore", "blog:article:purge", "blog:category:query",
            "blog:category:create", "blog:category:update", "blog:category:delete",
            "blog:tag:query", "blog:tag:create", "blog:tag:update",
            "blog:tag:delete", "blog:comment:query", "blog:comment:review",
            "blog:comment:moderate", "blog:comment:create", "blog:comment:deleteOwn",
            "blog:article:like", "blog:link:query", "blog:link:create",
            "blog:link:update", "blog:link:delete", "blog:file:query",
            "blog:file:upload", "blog:file:delete", "blog:config:query",
            "blog:config:update", "sys:user:query", "sys:user:create",
            "sys:user:update", "sys:user:assignRole", "sys:user:delete",
            "sys:role:query", "sys:role:create", "sys:role:update",
            "sys:role:delete", "sys:role:grant", "sys:menu:query",
            "sys:menu:create", "sys:menu:update", "sys:menu:delete",
            "sys:permission:query", "sys:permission:create", "sys:permission:update",
            "sys:permission:delete", "site:ownerProfile:query", "site:ownerProfile:update",
            "home:social:query", "home:social:create", "home:social:update",
            "home:social:delete", "cv:experience:query", "cv:experience:create",
            "cv:experience:update", "cv:experience:delete", "cv:skill:query",
            "cv:skill:create", "cv:skill:update", "cv:skill:delete",
            "blog:message:query", "blog:message:review", "blog:message:moderate",
            "blog:message:create", "blog:message:deleteOwn", "blog:music:query",
            "blog:music:create", "blog:music:update", "blog:music:delete",
            "blog:rss:query", "blog:rss:update", "blog:rss:delete",
            "blog:rss:subscribe", "blog:rss:unsubscribe", "blog:visitor:query",
            "blog:visitor:block", "blog:visitor:unblock", "blog:visitor:delete",
            "blog:view:query", "blog:view:delete", "blog:statistics:query",
            "sys:log:query", "sys:log:delete");
}
