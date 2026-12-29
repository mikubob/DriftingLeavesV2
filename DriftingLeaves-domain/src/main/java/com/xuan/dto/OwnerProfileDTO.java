package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 站长名片保存参数。
 */
@Getter
@RequiredArgsConstructor(onConstructor_ = @JsonCreator)
public class OwnerProfileDTO {

    /**
     * 展示昵称
     */
    @NotBlank
    @Size(max = 64)
    private final String nickname;

    /**
     * 个人标语
     */
    @NotNull
    @Size(max = 100)
    private final String tagline;

    /**
     * 简介
     */
    @JsonProperty(required = true)
    @Size(max = 500)
    private final String description;

    /**
     * 公开头像
     */
    @JsonProperty(required = true)
    @Size(max = 2048)
    private final String avatar;

    /**
     * 个人网站
     */
    @JsonProperty(required = true)
    @Size(max = 2048)
    private final String website;

    /**
     * 公开邮箱
     */
    @JsonProperty(required = true)
    @Size(max = 254)
    @Email
    @Pattern(regexp = ".+")
    private final String publicEmail;

    /**
     * GitHub 主页
     */
    @JsonProperty(required = true)
    @Size(max = 2048)
    private final String githubUrl;

    /**
     * 所在地
     */
    @JsonProperty(required = true)
    @Size(max = 100)
    private final String location;
}
