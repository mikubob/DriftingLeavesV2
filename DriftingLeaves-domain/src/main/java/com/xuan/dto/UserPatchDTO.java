package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;

/**
 * 账号更新参数类，只修改本次提交的资料、状态和角色，未提交的字段保留原值。
 */
@Getter
public class UserPatchDTO extends UserFormDTO {

    /**
     * 新邮箱验证码，未提交时为 null，显式提交的无效值按空串处理
     */
    private String emailCode;

    /**
     * 保留验证码的前导零，非文本值交给换绑流程按无效码处理。
     *
     * @param emailCode 请求提交的原始验证码
     */
    @JsonSetter("emailCode")
    public void setEmailCode(Object emailCode) {
        this.emailCode = emailCode instanceof String text ? text : "";
    }

    /**
     * 只要改了资料或状态，就需要编辑权限。清空头像或简介也算修改。
     *
     * @return 是否提交资料、状态或换绑验证码
     */
    public boolean hasProfile() {
        return getNickname() != null || hasEmail() || hasAvatar() || hasIntro()
                || getStatus() != null || emailCode != null;
    }
}
