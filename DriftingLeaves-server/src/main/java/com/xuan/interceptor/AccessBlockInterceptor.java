package com.xuan.interceptor;

import com.xuan.service.stats.IVisitorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/**
 * 按入口检查 IP 封禁，统计未匹配的路由。
 */
@RequiredArgsConstructor
public class AccessBlockInterceptor implements HandlerInterceptor {

    private final IVisitorService visitorService;
    /** 公开站点还需检查后台设置的手动封禁。 */
    private final boolean publicSite;

    /**
     * 先拒绝自动封禁中的请求，防止反复命中未知路由继续计数。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param handler 匹配的处理器
     * @return 预检或不在自动封禁期时放行
     */
    @Override
    @NullMarked
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        response.setHeader("Cache-Control", "no-store");
        if (!"OPTIONS".equals(request.getMethod())) {
            String ip = request.getRemoteAddr();
            visitorService.checkAutomaticBlock(ip);
            if (publicSite) {
                visitorService.checkBlockedAddress(ip);
            }
        }
        return true;
    }

    /**
     * 仅统计由静态资源处理器返回的 404，排除业务接口主动返回的 404。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param handler 本次请求匹配的处理器
     * @param ex 请求结束时未被处理的异常，正常完成或异常已处理时为空
     */
    @Override
    @NullMarked
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, @Nullable Exception ex) {
        if (handler instanceof ResourceHttpRequestHandler && response.getStatus() == 404) {
            visitorService.recordMissingPath(request.getRemoteAddr());
        }
    }
}
