package com.xuan.security;

import java.util.List;
import java.util.Set;

/**
 * 鉴权路径及权限码策略。角色和账号的实际授权由数据库决定。Spring MVC 匹配时已去掉应用前缀 /api。
 */
public final class SecurityConst {

    private SecurityConst() {
    }

    /**
     * 后台管理接口，除了登录还需要后台入口权限。
     */
    public static final String ADMIN_PATH = "/admin/**";

    /** 无需会话的文章读取路径，单段通配符只匹配文章别名。 */
    public static final List<String> PUBLIC_ARTICLE_PATHS = List.of(
            "/blog/articles", "/blog/articles/*", "/blog/navigation");

    /**
     * 登录前不自动使用旧凭据。第三方绑定由服务按原站点和操作核对会话。
     */
    public static final List<String> PUBLIC_AUTH_PATHS = List.of(
            "/auth/captcha", "/auth/email-codes", "/auth/login", "/auth/oauth/providers",
            "/auth/oauth/{source}/authorize", "/auth/oauth/{source}/callback", "/auth/oauth/exchange");

    /**
     * 用户失去后台权限后仍可退出当前会话。
     */
    public static final String LOGOUT_PATH = "/auth/logout";

    /**
     * 对应 sys_permission 表中的后台入口权限码。
     */
    public static final String ADMIN_ACCESS = "admin:access";

    /**
     * 这些内置权限不能从字典删除。账号能否使用，仍要看角色分配。
     */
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

    /**
     * 至少一个启用账号要通过一个或多个 ALL 角色拿到以下全部权限。
     */
    public static final Set<String> RECOVERY_PERMISSIONS = Set.of(
            ADMIN_ACCESS, "sys:user:query", "sys:user:create", "sys:user:update", "sys:user:assignRole",
            "sys:role:query", "sys:role:create", "sys:role:update", "sys:role:delete", "sys:role:grant",
            "sys:menu:query", "sys:menu:create", "sys:menu:update", "sys:menu:delete",
            "sys:permission:query", "sys:permission:create", "sys:permission:update", "sys:permission:delete");

    /**
     * 注册默认角色只能从以下权限中选，已停用的权限也要检查。
     */
    public static final Set<String> REGISTRATION_PERMISSIONS = Set.of(
            "blog:comment:create", "blog:comment:deleteOwn", "blog:article:like",
            "blog:message:create", "blog:message:deleteOwn", "blog:rss:subscribe", "blog:rss:unsubscribe");
}
