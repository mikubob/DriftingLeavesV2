package com.xuan.constants;

import java.util.List;

/**
 * 鉴权路径常量。Spring MVC 匹配时已去掉应用前缀 /api/v1。
 */
public final class SecurityConst {

    private SecurityConst() {}

    /** 前台登录接口，例如 /article/auth/me 和 /blog/comment/auth/me。 */
    public static final List<String> LOGIN_PATHS = List.of(
            "/*/auth/**",
            "/blog/*/auth/**"
    );

    /** 后台管理接口，除了登录还需要后台入口权限。 */
    public static final List<String> ADMIN_PATHS = List.of(
            "/admin/**",
            "/sys/**",
            "/menu/**",
            "/role/**",
            "/permission/**"
    );

    /** 后台登录前需要访问的接口，仅豁免后台入口校验。 */
    public static final List<String> PUBLIC_ADMIN_PATHS = List.of(
            "/admin/admin/login",
            "/admin/admin/sendCode"
    );

    /** 用户失去后台权限后仍可退出当前会话。 */
    public static final List<String> LOGOUT_PATHS = List.of(
            "/user/logout",
            "/admin/admin/logout"
    );

    /** 对应 sys_permission 表中的后台入口权限码。 */
    public static final String ADMIN_ACCESS = "admin:access";
}
