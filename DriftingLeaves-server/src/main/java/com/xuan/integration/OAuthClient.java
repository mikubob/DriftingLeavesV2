package com.xuan.integration;

import com.xuan.config.properties.OAuthProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 只访问固定的平台端点。平台令牌仅用于本次查询，业务层只收到稳定身份。
 */
@Component
public class OAuthClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final OAuthProperties oAuthProperties;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    /**
     * 使用有超时限制且不跟随重定向的客户端。
     *
     * @param oAuthProperties 平台应用配置
     * @param jsonMapper 平台响应解析器
     */
    @Autowired
    public OAuthClient(OAuthProperties oAuthProperties, JsonMapper jsonMapper) {
        this(oAuthProperties, jsonMapper, HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
    }

    /**
     * 分离传输层，允许离线验证请求与响应。
     *
     * @param oAuthProperties 平台应用配置
     * @param jsonMapper 平台响应解析器
     * @param httpClient 平台请求客户端
     */
    OAuthClient(OAuthProperties oAuthProperties, JsonMapper jsonMapper, HttpClient httpClient) {
        this.oAuthProperties = oAuthProperties;
        this.jsonMapper = jsonMapper;
        this.httpClient = httpClient;
    }

    /**
     * 使用固定回调地址，不接收前端指定的跳转目标。
     *
     * @param source 已启用的平台
     * @param state 本次授权的随机状态
     * @return 浏览器应访问的授权地址
     */
    public String authorizationUrl(String source, String state) {
        String endpoint = switch (source) {
            case "GITHUB" -> "https://github.com/login/oauth/authorize?";
            case "GITEE" -> "https://gitee.com/oauth/authorize?scope=user_info&";
            case "QQ" -> "https://graph.qq.com/oauth2.0/authorize?scope=get_user_info&";
            default -> throw new IllegalArgumentException("未知平台");
        };
        return endpoint + "response_type=code&client_id=" + encode(oAuthProperties.platform(source).getClientId())
                + "&redirect_uri=" + callbackAddress(source) + "&state=" + encode(state);
    }

    /**
     * 用授权码换取平台身份。失败时丢弃平台原文和可能带有凭据的异常。
     *
     * @param source 已核验的平台
     * @param code 平台授权码
     * @return 稳定身份，平台拒绝或响应异常时返回空值
     */
    public String resolveIdentity(String source, String code) {
        try {
            // 1. 先取令牌，平台错误响应不能继续查询身份。
            OAuthProperties.Platform platform = oAuthProperties.platform(source);
            String form = "grant_type=authorization_code&client_id=" + encode(platform.getClientId())
                    + "&client_secret=" + encode(platform.getClientSecret())
                    + "&code=" + encode(code) + "&redirect_uri=" + callbackAddress(source);
            JsonNode result = request(tokenRequest(source, form));
            JsonNode token = result.path("access_token");
            if (!token.isString() || token.asString().isBlank()) {
                return null;
            }

            // 2. QQ 的 OpenID 与应用关联，必须同时核对应用 ID。
            if ("QQ".equals(source)) {
                JsonNode identity = request(HttpRequest.newBuilder(URI.create(
                        "https://graph.qq.com/oauth2.0/me?fmt=json&access_token=" + encode(token.asString()))));
                if (!platform.getClientId().equals(identity.path("client_id").asString())
                        || !identity.path("openid").isString()) {
                    return null;
                }
                String openId = identity.path("openid").asString();
                return openId.matches("[A-Za-z0-9_-]{1,255}") ? openId : null;
            }

            // 3. GitHub 和 Gitee 只认数字用户 ID，不用邮箱或可修改的昵称。
            String endpoint = "GITHUB".equals(source) ? "https://api.github.com/user" : "https://gitee.com/api/v5/user";
            JsonNode identity = request(HttpRequest.newBuilder(URI.create(endpoint))
                    .header("Authorization", "Bearer " + token.asString()));
            String userId = identity.path("id").asString();
            return userId.matches("[1-9][0-9]{0,254}") ? userId : null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    /**
     * QQ 按平台要求使用查询串，其余平台通过表单提交。
     *
     * @param source 已启用的平台
     * @param form 已编码的兑换参数
     * @return 待发送的令牌请求
     */
    private HttpRequest.Builder tokenRequest(String source, String form) {
        if ("QQ".equals(source)) {
            return HttpRequest.newBuilder(URI.create("https://graph.qq.com/oauth2.0/token?fmt=json&" + form));
        }
        String endpoint = "GITHUB".equals(source)
                ? "https://github.com/login/oauth/access_token" : "https://gitee.com/oauth/token";
        return HttpRequest.newBuilder(URI.create(endpoint))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form));
    }

    /**
     * 只解析成功的 JSON 响应。
     *
     * @param builder 请求构造器
     * @return 本次响应的 JSON 数据
     * @throws IOException 请求失败或平台拒绝授权
     * @throws InterruptedException 当前请求被中断
     */
    private JsonNode request(HttpRequest.Builder builder) throws IOException, InterruptedException {
        HttpRequest request = builder.timeout(TIMEOUT).header("Accept", "application/json").build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("平台请求失败");
        }
        JsonNode body = jsonMapper.readTree(response.body());
        if (!body.isObject() || body.has("error")) {
            throw new IOException("平台响应无效");
        }
        return body;
    }

    /**
     * 发起和兑换使用完全相同的回调地址。
     *
     * @param source 平台编码
     * @return 编码后的回调地址
     */
    private String callbackAddress(String source) {
        return encode(oAuthProperties.getCallbackBaseUrl().replaceFirst("/$", "")
                + "/api/auth/oauth/" + source + "/callback");
    }

    /**
     * 每个参数独立编码，保留授权码中的特殊字符。
     *
     * @param value 原始值
     * @return UTF-8 表单参数值
     */
    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
