package com.xuan.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 可发起授权的平台。
 */
@Data
@AllArgsConstructor
public class ProviderVO {

    /**
     * 发起授权时使用的平台编码
     */
    private String source;

    /**
     * 登录页展示的平台名称
     */
    private String displayName;
}
