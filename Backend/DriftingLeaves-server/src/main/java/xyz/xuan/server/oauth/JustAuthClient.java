package xyz.xuan.server.oauth;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import com.xkcoding.http.config.HttpConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import me.zhyd.oauth.config.AuthConfig;
import me.zhyd.oauth.enums.scope.AuthGiteeScope;
import me.zhyd.oauth.exception.AuthException;
import me.zhyd.oauth.model.AuthCallback;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthToken;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.AuthGiteeRequest;
import me.zhyd.oauth.request.AuthGithubRequest;
import me.zhyd.oauth.request.AuthRequest;
import me.zhyd.oauth.utils.PkceUtil;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.blog.UserOauthCallbackDTO;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.server.oauth.JustAuthStateCache.Authorization;
import xyz.xuan.server.properties.UserOauthProperties;
import xyz.xuan.server.properties.UserOauthProperties.Provider;
import xyz.xuan.server.properties.WebsiteProperties;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 通过 JustAuth 发起授权并获取第三方身份，平台凭据只在客户端内部使用
 */
@Component
@RequiredArgsConstructor
public class JustAuthClient {

    private final RestClient justAuthRestClient;
    private final JustAuthStateCache stateCache;
    private final UserOauthProperties userOauthProperties;
    private final WebsiteProperties websiteProperties;

    /**
     * 按平台枚举顺序列出当前可用的第三方登录方式
     *
     * @return 已启用的平台标识
     */
    public List<OauthSource> getEnabledSources() {
        return Arrays.stream(OauthSource.values())
                .filter(source -> getEnabledProvider(source) != null)
                .toList();
    }

    /**
     * 仅启用凭据齐全且回跳地址与博客授权完成页完全一致的平台
     *
     * @param source 平台标识
     * @return 平台应用配置，未启用时为空
     */
    public Provider getEnabledProvider(OauthSource source) {
        URI blog = websiteProperties.getBlog();
        if (blog == null) {
            return null;
        }
        Provider provider = userOauthProperties.getProvider(source);
        if (StrUtil.hasBlank(provider.getClientId(), provider.getClientSecret())) {
            return null;
        }
        String callback = StrUtil.removeSuffix(blog.toString(), "/") + "/oauth/callback/"
                + source.name().toLowerCase(Locale.ROOT);
        if (!callback.equals(provider.getRedirectUri())) {
            return null;
        }
        return provider;
    }

    /**
     * 生成授权地址，GitHub 仅访问公开资料并启用 S256 校验
     *
     * @param provider 平台应用配置
     * @return 带一次性状态的授权地址
     */
    public String authorize(Provider provider) {
        AuthRequest request = createRequest(provider);
        String state = IdUtil.simpleUUID();
        if (request instanceof AuthGiteeRequest) {
            return request.authorize(state);
        }

        // JustAuth 1.16.7 的 GitHub 请求未处理 PKCE，生成授权地址前一并缓存校验值
        String verifier = IdUtil.simpleUUID() + IdUtil.simpleUUID();
        stateCache.getAuthorization().setVerifier(verifier);
        String url = request.authorize(state);
        return UriComponentsBuilder.fromUriString(url)
                .replaceQueryParam("scope")
                .queryParam("code_challenge_method", "S256")
                .queryParam("code_challenge", PkceUtil.generateCodeChallenge("S256", verifier))
                .build(true)
                .toUriString();
    }

    /**
     * 校验回调，仅向业务层提供稳定 ID 和用户名
     *
     * @param provider             平台应用配置
     * @param userOauthCallbackDTO 平台授权码和状态
     * @return 第三方用户身份
     */
    public Identity login(Provider provider, UserOauthCallbackDTO userOauthCallbackDTO) {
        AuthRequest request = createRequest(provider);
        AuthCallback callback = AuthCallback.builder()
                .code(userOauthCallbackDTO.getCode())
                .state(userOauthCallbackDTO.getState())
                .build();
        AuthResponse<AuthUser> response = request.login(callback);
        if (!response.ok()) {
            if (response.getCode() == 500) {
                throw new BusinessException(500, MessageConstants.OAUTH_SERVICE_UNAVAILABLE);
            }
            throw new BusinessException(400, MessageConstants.OAUTH_CODE_INVALID);
        }
        AuthUser user = response.getData();
        String uuid = user.getUuid();
        boolean validId = ReUtil.isMatch("[1-9][0-9]{0,254}", uuid);
        if (!validId) {
            throw new BusinessException(400, "平台身份无效");
        }
        return new Identity(uuid, user.getUsername());
    }

    /**
     * 使用平台原生授权和响应解析，仅调整凭据传递方式和 GitHub 的 PKCE 参数
     *
     * @param provider 平台应用配置
     * @return 当前平台的授权请求
     */
    private AuthRequest createRequest(Provider provider) {
        Authorization authorization = stateCache.getAuthorization();
        AuthConfig config = AuthConfig.builder()
                .clientId(provider.getClientId())
                .clientSecret(provider.getClientSecret())
                .redirectUri(provider.getRedirectUri())
                .build();
        if (authorization.getSource() == OauthSource.GITHUB) {
            config.setHttpConfig(HttpConfig.builder().timeout(5000).build());
            return new AuthGithubRequest(config, stateCache) {
                /**
                 * 使用表单提交授权码和 PKCE 校验值
                 *
                 * @param code 授权码
                 * @return GitHub 表单格式的令牌响应
                 */
                @Override
                protected String doPostAuthorizationCode(String code) {
                    return exchangeCode(source.accessToken(), config, code, authorization.getVerifier());
                }

                /**
                 * 确认令牌有效后由 JustAuth 使用请求头获取 GitHub 用户资料
                 *
                 * @param token GitHub 令牌
                 * @return 平台用户资料
                 */
                @Override
                public AuthUser getUserInfo(AuthToken token) {
                    checkAccessToken(token);
                    try {
                        return super.getUserInfo(token);
                    } catch (AuthException exception) {
                        throw new AuthException(500, MessageConstants.OAUTH_SERVICE_UNAVAILABLE);
                    }
                }
            };
        }

        config.setScopes(List.of(AuthGiteeScope.USER_INFO.getScope()));
        return new AuthGiteeRequest(config, stateCache) {
            /**
             * 使用表单提交授权码
             *
             * @param code 授权码
             * @return Gitee JSON 格式的令牌响应
             */
            @Override
            protected String doPostAuthorizationCode(String code) {
                return exchangeCode(source.accessToken(), config, code, null);
            }

            /**
             * 将 Gitee 令牌放在请求头中，避免写入查询参数
             *
             * @param token Gitee 令牌
             * @return 平台用户资料原文
             */
            @Override
            protected String doGetUserInfo(AuthToken token) {
                checkAccessToken(token);
                return sendRequest(justAuthRestClient.get()
                        .uri(source.userInfo())
                        .header("Authorization", "token " + token.getAccessToken())
                        .accept(MediaType.APPLICATION_JSON));
            }
        };
    }

    /**
     * 通过表单提交应用密钥和授权码，保留各平台默认的响应格式
     *
     * @param url      平台换票地址
     * @param config   平台应用配置
     * @param code     授权码
     * @param verifier GitHub 校验值，Gitee 为空
     * @return 平台令牌响应原文
     */
    private String exchangeCode(String url, AuthConfig config, String code, String verifier) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", config.getClientId());
        form.add("client_secret", config.getClientSecret());
        form.add("redirect_uri", config.getRedirectUri());
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        if (verifier != null) {
            form.add("code_verifier", verifier);
        }
        return sendRequest(justAuthRestClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form));
    }

    /**
     * 缺少平台令牌时终止授权，避免继续请求用户资料
     *
     * @param token 平台令牌
     */
    private void checkAccessToken(AuthToken token) {
        if (StrUtil.isBlank(token.getAccessToken())) {
            throw new AuthException(400, MessageConstants.OAUTH_CODE_INVALID);
        }
    }

    /**
     * 区分票据错误和平台故障，不回传上游错误信息
     *
     * @param request 平台请求
     * @return 响应原文
     */
    private String sendRequest(RestClient.RequestHeadersSpec<?> request) {
        try {
            return request.retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(), (sent, response) -> {
                        if (response.getStatusCode().is4xxClientError()) {
                            throw new AuthException(400, MessageConstants.OAUTH_CODE_INVALID);
                        }
                        throw new AuthException(500, MessageConstants.OAUTH_SERVICE_UNAVAILABLE);
                    })
                    .requiredBody(String.class);
        } catch (RestClientException exception) {
            throw new AuthException(500, MessageConstants.OAUTH_SERVICE_UNAVAILABLE);
        }
    }

    /**
     * 本站登录和绑定所需的平台身份
     */
    @Data
    @AllArgsConstructor
    public static class Identity {

        // 平台稳定用户 ID
        private String uuid;

        // 平台用户名，仅用于首次注册
        private String username;
    }
}
