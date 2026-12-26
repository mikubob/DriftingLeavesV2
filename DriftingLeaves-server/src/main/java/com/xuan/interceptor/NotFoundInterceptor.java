package com.xuan.interceptor;

import com.xuan.service.stats.IBlockService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/**
 * 未知路由访问统计拦截器。
 */
@Component
@RequiredArgsConstructor
public class NotFoundInterceptor implements HandlerInterceptor {

    private final IBlockService blockService;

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
            blockService.notFound(request);
        }
    }
}
