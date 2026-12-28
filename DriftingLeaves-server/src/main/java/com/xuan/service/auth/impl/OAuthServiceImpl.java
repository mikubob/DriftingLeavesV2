package com.xuan.service.auth.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.xuan.dto.auth.OAuthCallbackDTO;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.exception.AuthException;
import com.xuan.integration.oauth.OAuthClient;
import com.xuan.properties.OAuthProperties;
import com.xuan.properties.SiteProperties;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.LoginMethodGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.session.SessionClient;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.auth.IOAuthBindingService;
import com.xuan.service.auth.IOAuthService;
import com.xuan.service.auth.ISessionService;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.OAuthAuthorizeVO;
import com.xuan.vo.auth.OAuthExchangeVO;
import com.xuan.vo.auth.ProviderVO;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 网页授权流程，跨站回调只取平台身份，回到原站点后再登录或绑定。
 */
@Service
@RequiredArgsConstructor
public class OAuthServiceImpl implements IOAuthService {

    private static final Map<String, String> NAMES = Map.of("GITHUB", "GitHub", "GITEE", "Gitee", "QQ", "QQ");
    private static final String BROWSER = "__Host-dl-oauth-browser";
    private static final String STATE = "drifting-leaves:oauth:state:";
    private static final String TICKET = "drifting-leaves:oauth:ticket:";
    private static final int STATE_SECONDS = 300;
    private static final int TICKET_SECONDS = 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OAuthProperties oAuthProperties;
    private final SiteProperties siteProperties;
    private final OAuthClient oAuthClient;
    private final IOAuthBindingService oAuthBindingService;
    private final LoginMethodGuard loginMethodGuard;
    private final ISessionService sessionService;
    private final SessionCredentials sessionCredentials;
    private final SaTokenAuthorization saTokenAuthorization;
    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;

    /**
     * 服务端保存发起信息，网页会话只留摘要。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    private static class Authorization {

        /**
         * 发起授权的网页端
         */
        private SessionClient client;

        /**
         * 第三方平台编码
         */
        private String source;

        /**
         * 发起时选择的登录或绑定操作
         */
        private String operation;

        /**
         * 绑定时核验的本站账号 ID，登录时为空
         */
        private Long userId;

        /**
         * 发起时的本站会话摘要，用于兑换时检查是否换号
         */
        @ToString.Exclude
        private String session;
    }

    /**
     * 登录票据同时记录原绑定主键，防止解绑再绑定后误登录另一账号。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    private static class Exchange {

        /**
         * 发起时保存的授权信息
         */
        @ToString.Exclude
        private Authorization authorization;

        /**
         * 回调确认的第三方用户标识
         */
        @ToString.Exclude
        private String uuid;

        /**
         * 登录时查到的绑定记录 ID，绑定操作时为空
         */
        private Long bindingId;
    }

    /**
     * 先核对网页来源，避免将配置凭据返回浏览器。
     *
     * @param request 发起网页的请求
     * @return 已启用的平台及展示名称
     */
    @Override
    public List<ProviderVO> listProviders(HttpServletRequest request) {
        webClient(request);
        return oAuthProperties.enabledSources().stream()
                .map(source -> new ProviderVO(source, NAMES.get(source)))
                .toList();
    }

    /**
     * 绑定时记录当前账号和会话，登录时也保留发起时的本站 Cookie 摘要。
     *
     * @param source 平台编码
     * @param operation 登录或绑定
     * @param request 发起网页的请求
     * @param response 写入短期浏览器凭据的响应
     * @return 授权地址和状态有效秒数
     */
    @Override
    public OAuthAuthorizeVO authorize(String source, String operation, HttpServletRequest request,
                                      HttpServletResponse response) {
        // 1. 只有绑定需要预期账号和近期登录，不能相信网页自行提交的账号。
        SessionClient client = webClient(request);
        requireEnabled(source);
        Long userId = "BIND".equals(operation) ? bindingUser(request, client) : null;
        Authorization authorization = new Authorization(client, source, operation, userId,
                sessionHash(request, client));

        // 2. 第三方顶层导航不会带 Strict 会话。单独的 Lax 随机值不授予任何账号权限。
        Cookie previous = WebUtils.getCookie(request, BROWSER);
        String browser = previous == null ? randomValue() : browserValue(request);
        String state = randomValue();
        String key = STATE + source + ":" + digest(browser, state);
        stringRedisTemplate.opsForValue().set(key, jsonMapper.writeValueAsString(authorization),
                Duration.ofSeconds(STATE_SECONDS));
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(BROWSER, browser)
                .secure(true).httpOnly(true).sameSite("Lax").path("/")
                .maxAge(STATE_SECONDS + TICKET_SECONDS + 30).build().toString());
        return new OAuthAuthorizeVO(oAuthClient.authorizationUrl(source, state), STATE_SECONDS);
    }

    /**
     * 先核验并消费状态，再访问平台。回调不写账号、不签发会话。
     *
     * @param source 回调路径中的平台
     * @param callbackDTO 已排除重复字段的参数
     * @param request 跨站导航请求
     * @return 只包含票据或固定错误码的完成页地址
     */
    @Override
    public URI callback(String source, OAuthCallbackDTO callbackDTO, HttpServletRequest request) {
        // 1. 找不到可信发起站点时直接拒绝，不根据 Referer、Host 或查询串跳转。
        rejectMobile(request);
        requireEnabled(source);
        String browser = browserValue(request);
        String key = STATE + source + ":" + digest(browser, callbackDTO.getState());
        Authorization authorization = consume(key, Authorization.class);
        URI base = authorization.getClient() == SessionClient.BLOG
                ? siteProperties.getBlogBaseUrl() : siteProperties.getAdminBaseUrl();
        String page = base.toString().replaceFirst("/$", "") + "/oauth/complete#";

        // 2. 只接受 GitHub 的固定签发方。错误描述可能含有敏感信息，不能转发。
        if (callbackDTO.getIssuer() != null && (!"GITHUB".equals(source)
                || !"https://github.com/login/oauth".equals(callbackDTO.getIssuer()))) {
            throw new IllegalArgumentException("平台签发方不符");
        }
        if (callbackDTO.getError() != null) {
            return URI.create(page + ("access_denied".equals(callbackDTO.getError())
                    ? "error=OAUTH_DENIED" : "error=OAUTH_FAILED"));
        }

        // 3. 未绑定的登录只返回提示，不能根据平台邮箱自动建号或关联。
        String uuid = oAuthClient.resolveIdentity(source, callbackDTO.getCode());
        if (uuid == null) {
            return URI.create(page + "error=OAUTH_FAILED");
        }
        Long bindingId = null;
        if ("LOGIN".equals(authorization.getOperation())) {
            SysUserOAuth binding = oAuthBindingService.findIdentity(source, uuid);
            if (binding == null) {
                return URI.create(page + "error=OAUTH_NOT_BOUND");
            }
            bindingId = binding.getOauthId();
        }

        // 4. 票据仅供原站点和原浏览器兑换，片段不携带平台标识或会话。
        String ticket = randomValue();
        String ticketKey = TICKET + authorization.getClient() + ":" + digest(browser, ticket);
        stringRedisTemplate.opsForValue().set(ticketKey,
                jsonMapper.writeValueAsString(new Exchange(authorization, uuid, bindingId)),
                Duration.ofSeconds(TICKET_SECONDS));
        return URI.create(page + "ticket=" + ticket + "&operation=" + authorization.getOperation());
    }

    /**
     * 只按票据记录的操作执行，换号、换会话和重复兑换均不生效。
     *
     * @param ticket 回调片段中的短期票据
     * @param request 原站点的请求
     * @param response 登录成功时写入会话的响应
     * @return 原操作和对应结果
     */
    @Override
    public OAuthExchangeVO exchange(String ticket, HttpServletRequest request, HttpServletResponse response) {
        // 1. 来源和浏览器一起参与取键，同一票据只能由一个请求取出。
        SessionClient client = webClient(request);
        String key = TICKET + client + ":" + digest(browserValue(request), ticket);
        Exchange exchange = consume(key, Exchange.class);
        Authorization authorization = exchange.getAuthorization();
        String source = authorization.getSource();
        requireEnabled(source);
        if (!Objects.equals(authorization.getSession(), sessionHash(request, client))) {
            throw AuthException.accountChanged();
        }

        // 2. 绑定仍须验证当前会话。成功时只返回绑定摘要，不能切换账号。
        if ("BIND".equals(authorization.getOperation())) {
            long userId = bindingUser(request, client);
            if (userId != authorization.getUserId()) {
                throw AuthException.accountChanged();
            }
            BindingVO binding = oAuthBindingService.bindPlatform(userId, source, exchange.getUuid());
            return new OAuthExchangeVO("BIND", null, binding);
        }

        // 3. 登录前重新核对绑定，账号状态、后台入口和菜单沿用普通登录。
        SysUserOAuth binding = oAuthBindingService.findIdentity(source, exchange.getUuid());
        if (binding == null || !binding.getOauthId().equals(exchange.getBindingId())) {
            throw AuthException.notBound();
        }
        SessionVO session = sessionService.login(binding.getUserId(), client, exchange.getBindingId(),
                request, response);
        return new OAuthExchangeVO("LOGIN", session, null);
    }

    /**
     * 仅按当前会话的账号查询，停用的平台也可见。
     *
     * @return 本人绑定摘要
     */
    @Override
    public List<BindingVO> listBindings() {
        return oAuthBindingService.listBindings(StpUtil.getLoginIdAsLong());
    }

    /**
     * 近期认证后按平台解除本人绑定。
     *
     * @param source 已知的平台编码
     */
    @Override
    public void unbindPlatform(String source) {
        loginMethodGuard.checkRecentLogin();
        oAuthProperties.platform(source);
        oAuthBindingService.unbindPlatform(StpUtil.getLoginIdAsLong(), source);
    }

    /**
     * 在两次同站写请求中核对会话、入口、预期账号和认证时间。
     *
     * @param request 同站写请求
     * @param client 已核验的网页终端
     * @return 已验证的本人账号 ID
     */
    private long bindingUser(HttpServletRequest request, SessionClient client) {
        // 1. 从本次请求恢复登录凭证，管理网页还要核对后台入口权限。
        String token = sessionCredentials.resolveToken(request);
        if (token == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        StpUtil.setTokenValueToStorage(token);
        saTokenAuthorization.checkActiveLogin();
        if (client == SessionClient.ADMIN) {
            StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
        }

        // 2. 发起和兑换时都要防止换号，绑定前再次确认近期认证仍然有效。
        long userId = StpUtil.getLoginIdAsLong();
        sessionCredentials.checkExpected(request, userId);
        loginMethodGuard.checkRecentLogin();
        return userId;
    }

    /**
     * 只允许博客和管理网页从自己的来源发起请求。
     *
     * @param request 网页请求
     * @return 已核验的网页终端
     */
    private SessionClient webClient(HttpServletRequest request) {
        rejectMobile(request);
        return sessionCredentials.loginClient(request);
    }

    /**
     * 回调同样不能接受移动凭据。
     *
     * @param request 当前请求
     */
    private void rejectMobile(HttpServletRequest request) {
        if (request.getHeader("X-Client") != null || request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "请使用网页授权");
        }
    }

    /**
     * 取当前站点的会话摘要。匿名登录发起时允许没有 Cookie。
     *
     * @param request 同站请求
     * @param client 发起站点
     * @return 会话摘要或空值
     */
    private String sessionHash(HttpServletRequest request, SessionClient client) {
        Cookie cookie = WebUtils.getCookie(request, client.getCookieName());
        return cookie == null ? null : DigestUtil.sha256Hex(cookie.getValue());
    }

    /**
     * 拒绝停用平台的授权和在途票据。
     *
     * @param source 平台编码
     */
    private void requireEnabled(String source) {
        if (!oAuthProperties.platform(source).isEnabled()) {
            throw new IllegalArgumentException("平台未启用");
        }
    }

    /**
     * 浏览器凭据不允许省略或由查询参数代替。
     *
     * @param request 当前请求
     * @return 短期随机值
     */
    private String browserValue(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, BROWSER);
        if (cookie == null || !cookie.getValue().matches("[a-f0-9]{64}")) {
            throw new IllegalArgumentException("浏览器凭据无效");
        }
        return cookie.getValue();
    }

    /**
     * 读取并删除一次性凭据，过期与重放统一拒绝。
     *
     * @param key 当前流程的 Redis 键
     * @param type 凭据对应的服务端记录类型
     * @param <T> 授权或兑换记录
     * @return 仅本次请求可用的记录
     */
    private <T> T consume(String key, Class<T> type) {
        String value = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (value == null) {
            throw new IllegalArgumentException("授权已失效");
        }
        return jsonMapper.readValue(value, type);
    }

    /**
     * Redis 键不保存浏览器凭据、状态或票据原文。
     *
     * @param browser 短期浏览器凭据
     * @param value 状态或票据
     * @return 本次操作的摘要
     */
    private String digest(String browser, String value) {
        return DigestUtil.sha256Hex(browser + ":" + value);
    }

    /**
     * 为每次授权和兑换独立生成随机值。
     *
     * @return 可直接放入地址片段的十六进制字符串
     */
    private String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
