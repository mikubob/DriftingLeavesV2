package com.xuan.dto.auth;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 平台回调参数，拒绝重复键和未声明字段，不保留平台错误原文。
 */
@Getter
@RequiredArgsConstructor
public class OAuthCallbackDTO {

    private static final Set<String> FIELDS = Set.of("state", "code", "error", "iss", "error_description");

    /**
     * 用于核对原授权请求的随机状态值
     */
    private final String state;
    /**
     * 平台授权码，授权失败时可为空
     */
    private final String code;
    /**
     * 平台返回的错误码，授权成功时为空
     */
    private final String error;
    /**
     * 平台声明的签发方，对应可选查询参数 iss
     */
    private final String issuer;

    /**
     * 只接收授权码和错误二者之一，保留可选的签发方供平台核对。
     *
     * @param parameters 回调查询参数
     * @return 结构完整的回调
     */
    public static OAuthCallbackDTO parse(Map<String, List<String>> parameters) {
        // 1. 每个字段只能出现一次，不能由框架随意选取其中一个。
        if (!FIELDS.containsAll(parameters.keySet())
                || parameters.values().stream().anyMatch(values -> values.size() != 1 || values.getFirst().isBlank())) {
            throw new IllegalArgumentException("回调字段不合法");
        }

        // 2. 不从查询串接受操作、账号或跳转目标。
        if (!parameters.containsKey("state") || !parameters.get("state").getFirst().matches("[a-f0-9]{64}")
                || parameters.containsKey("code") == parameters.containsKey("error")
                || parameters.containsKey("code") && parameters.containsKey("error_description")) {
            throw new IllegalArgumentException("回调参数不完整");
        }
        return new OAuthCallbackDTO(parameters.get("state").getFirst(),
                parameters.containsKey("code") ? parameters.get("code").getFirst() : null,
                parameters.containsKey("error") ? parameters.get("error").getFirst() : null,
                parameters.containsKey("iss") ? parameters.get("iss").getFirst() : null);
    }
}
