package com.xuan.security.authorization;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.security.SecurityConst;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;

/**
 * 按请求入口和登录注解核对终端、会话及后台访问权限。
 */
@Component
@RequiredArgsConstructor
public class RequestAccessGuard {

    private final SaTokenAuthorization saTokenAuthorization;

    /**
     * 校验后台登录状态、终端和入口权限，具体操作权限由控制器注解检查。
     *
     * @param handler 本次请求匹配的处理器
     */
    public void checkAdmin(Object handler) {
        if (handler instanceof HandlerMethod) {
            saTokenAuthorization.checkActiveLogin();
            if ("blog".equals(StpUtil.getLoginDeviceType())) {
                throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
            }
            StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
        }
    }

    /**
     * 核对登录账号是否启用，管理网页和手机还要保留后台入口权限。
     *
     * @param handler 本次请求匹配的处理器
     */
    public void checkLoginAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return;
        }

        boolean methodRequiresLogin = method.hasMethodAnnotation(SaCheckLogin.class);
        boolean classRequiresLogin = AnnotatedElementUtils.hasAnnotation(method.getBeanType(), SaCheckLogin.class);
        if (methodRequiresLogin || classRequiresLogin) {
            saTokenAuthorization.checkActiveLogin();
            if (!"blog".equals(StpUtil.getLoginDeviceType())) {
                StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
            }
        }
    }
}
