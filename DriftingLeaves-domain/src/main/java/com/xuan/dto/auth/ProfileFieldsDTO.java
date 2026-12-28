package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.xuan.utils.EmailUtil;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * 本人和后台账号表单共用的资料字段。
 */
@Getter
public abstract class ProfileFieldsDTO {

    /**
     * 账号昵称
     */
    @Size(min = 1, max = 64)
    @JsonSetter(nulls = Nulls.FAIL)
    private String nickname;

    /**
     * 去掉首尾空格并转成小写的邮箱
     */
    @Email
    @Size(min = 1, max = 254)
    private String email;

    /**
     * 公开头像地址
     */
    @Size(max = 2048)
    private String avatar;

    /**
     * 个人简介
     */
    @Size(max = 500)
    private String intro;

    /**
     * 是否提交邮箱，用于区分未修改和显式传入 null
     */
    @Getter(AccessLevel.NONE)
    private boolean emailSubmitted;

    /**
     * 是否提交头像，未提交时保留原头像，显式传入 null 时清空
     */
    @Getter(AccessLevel.NONE)
    private boolean avatarSubmitted;

    /**
     * 是否提交简介，未提交时保留原简介，显式传入 null 时清空
     */
    @Getter(AccessLevel.NONE)
    private boolean introSubmitted;

    /**
     * 判断请求中是否包含邮箱字段。
     *
     * @return 已提交邮箱时返回 true，显式传入 null 也算提交
     */
    public boolean hasEmail() {
        return emailSubmitted;
    }

    /**
     * 判断请求中是否包含头像字段。
     *
     * @return 已提交头像时返回 true，显式传入 null 也算提交
     */
    public boolean hasAvatar() {
        return avatarSubmitted;
    }

    /**
     * 判断请求中是否包含简介字段。
     *
     * @return 已提交简介时返回 true，显式传入 null 也算提交
     */
    public boolean hasIntro() {
        return introSubmitted;
    }

    /**
     * 设置昵称，不能显式清空。
     *
     * @param nickname 原始昵称
     */
    public void setNickname(String nickname) {
        this.nickname = nickname.strip();
    }

    /**
     * 沿用登录时的邮箱格式。账号已经绑定邮箱时，保存前还会检查是否被清空。
     *
     * @param email 原始邮箱
     */
    public void setEmail(String email) {
        emailSubmitted = true;
        this.email = EmailUtil.normalize(optionalText(email));
    }

    /**
     * 设置或清空头像。
     *
     * @param avatar 头像地址
     */
    public void setAvatar(String avatar) {
        avatarSubmitted = true;
        this.avatar = optionalText(avatar);
    }

    /**
     * 设置或清空简介。
     *
     * @param intro 个人简介
     */
    public void setIntro(String intro) {
        introSubmitted = true;
        this.intro = optionalText(intro);
    }

    /**
     * 空白文本按清空处理。
     *
     * @param value 提交值
     * @return 去除首尾空白的文本或 null
     */
    private String optionalText(String value) {
        return value != null && !value.isBlank() ? value.strip() : null;
    }
}
