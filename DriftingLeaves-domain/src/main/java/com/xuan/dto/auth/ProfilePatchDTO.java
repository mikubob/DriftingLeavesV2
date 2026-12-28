package com.xuan.dto.auth;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import lombok.Getter;
import lombok.Setter;

/**
 * 本人资料修改参数，换绑码只随新邮箱提交。
 */
@Getter
public class ProfilePatchDTO extends ProfileFieldsDTO {

    /**
     * 仅实际换绑时使用的新邮箱验证码
     */
    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @Setter
    private String emailCode;
}
