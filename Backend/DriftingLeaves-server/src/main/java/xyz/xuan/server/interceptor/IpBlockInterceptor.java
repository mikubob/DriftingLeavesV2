package xyz.xuan.server.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.server.service.IpBlockService;

/**
 * 博客、首页和简历的 IP 封禁检查
 */
@Component
@RequiredArgsConstructor
public class IpBlockInterceptor implements HandlerInterceptor {

    private final IpBlockService ipBlockService;

    /**
     * 在鉴权和限流前检查客户端 IP
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  请求处理器
     * @return 无需检查或未命中封禁规则时返回 true
     * @throws BusinessException 当前 IP 已被封禁
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        // 客户端地址由 Tomcat 按可信代理配置解析
        String clientIp = request.getRemoteAddr();
        boolean blocked = ipBlockService.isIpBlocked(clientIp);
        if (blocked) {
            throw new BusinessException(403, "当前 IP 已被封禁");
        }
        return true;
    }
}
