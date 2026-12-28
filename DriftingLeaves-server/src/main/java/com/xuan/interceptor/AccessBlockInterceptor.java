package com.xuan.interceptor;

import com.xuan.service.stats.IBlockService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 公开接口访问拦截器。
 */
@Component
@RequiredArgsConstructor
public class AccessBlockInterceptor implements HandlerInterceptor {

    private final IBlockService blockService;

    /**
     * 禁止缓存公开接口的响应，跨域预检请求跳过封禁检查。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param handler 本次请求匹配的处理器
     * @return 预检或通过封禁检查时返回 true
     * @throws org.springframework.web.server.ResponseStatusException 客户端 IP 已被封禁或暂时无法核验封禁状态
     */
    @Override
    @NullMarked
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 同一地址按来源返回不同内容，避免代理缓存跨站复用资料或票据。
        response.setHeader("Cache-Control", "no-store");
        if (!"OPTIONS".equals(request.getMethod())) {
            blockService.checkBlockedAddress(request);
        }
        return true;
    }
}
