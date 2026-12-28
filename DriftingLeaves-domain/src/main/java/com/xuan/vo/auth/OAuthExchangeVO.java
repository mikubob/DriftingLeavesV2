package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

/**
 * 按原始操作只返回登录会话或绑定摘要。
 */
@Data
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OAuthExchangeVO {

    /**
     * 票据对应的操作，LOGIN 登录或 BIND 绑定
     */
    private String operation;

    /**
     * 登录成功后的会话，绑定时省略
     */
    @ToString.Exclude
    private SessionVO session;

    /**
     * 绑定成功后的平台摘要，登录时省略
     */
    private BindingVO binding;
}
