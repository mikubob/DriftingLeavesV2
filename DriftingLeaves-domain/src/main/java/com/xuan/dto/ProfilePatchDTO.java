package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;

/**
 * 本人资料修改参数，换绑码只随新邮箱提交。
 */
@Getter
public class ProfilePatchDTO extends ProfileFieldsDTO {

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
}
