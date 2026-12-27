package com.xuan.vo.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

/**
 * <p>
 * 验证码视图类 - 返回一次性验证码标识与有效期，图片和数学题只返回其中一项。
 * </p>
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CaptchaVO {

    /**
     * 校验时由请求头传回的标识
     */
    private String captchaId;

    /**
     * 有效秒数
     */
    private int expiresIn;

    /**
     * PNG 图片的 Base64编码
     */
    private String imageBase64;

    /**
     * 前台发言使用的数学题
     */
    private String question;
}
