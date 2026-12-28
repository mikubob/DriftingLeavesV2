package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

/**
 * 站长名片保存参数。
 */
@Getter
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
    @Size(max = 500)
    private final String description;

    /**
     * 公开头像
     */
    @Size(max = 2048)
    private final String avatar;

    /**
     * 个人网站
     */
    @Size(max = 2048)
    private final String website;

    /**
     * 公开邮箱
     */
    @Size(max = 254)
    @Email
    @Pattern(regexp = ".+")
    private final String publicEmail;

    /**
     * GitHub 主页
     */
    @Size(max = 2048)
    private final String githubUrl;

    /**
     * 所在地
     */
    @Size(max = 100)
    private final String location;

    /**
     * 接收站长名片表单，校验字段类型。
     *
     * @param nickname 展示昵称
     * @param tagline 个人标语
     * @param description 简介
     * @param avatar 公开头像
     * @param website 个人网站
     * @param publicEmail 公开邮箱
     * @param githubUrl GitHub 主页
     * @param location 所在地
     */
    @JsonCreator
    public OwnerProfileDTO(
            @JsonProperty(value = "nickname", required = true) String nickname,
            @JsonProperty(value = "tagline", required = true) String tagline,
            @JsonProperty(value = "description", required = true) String description,
            @JsonProperty(value = "avatar", required = true) String avatar,
            @JsonProperty(value = "website", required = true) String website,
            @JsonProperty(value = "publicEmail", required = true) String publicEmail,
            @JsonProperty(value = "githubUrl", required = true) String githubUrl,
            @JsonProperty(value = "location", required = true) String location) {
        this.nickname = nickname;
        this.tagline = tagline;
        this.description = description;
        this.avatar = avatar;
        this.website = website;
        this.publicEmail = publicEmail;
        this.githubUrl = githubUrl;
        this.location = location;
    }
}
