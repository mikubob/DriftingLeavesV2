package com.xuan.dto.system;

import lombok.Getter;

/**
 * 后台账号部分更新参数，未提交的字段保持原值。
 */
@Getter
public class UserPatchDTO extends UserFormDTO {

    /** 仅实际换绑时使用的新邮箱验证码。 */
    private String emailCode;

    /**
     * 只要改了资料或状态，就需要编辑权限。清空头像或简介也算修改。
     *
     * @return 是否提交资料、状态或换绑验证码
     */
    public boolean hasProfile() {
        return getNickname() != null || hasEmail() || hasAvatar() || hasIntro()
                || getStatus() != null || emailCode != null;
    }

    /**
     * 按文本接收验证码，保留开头的 0。是否需要验证码由换绑流程判断。
     *
     * @param emailCode 新邮箱验证码
     */
    public void setEmailCode(Object emailCode) {
        this.emailCode = emailCode instanceof String code ? code : "";
    }
}
