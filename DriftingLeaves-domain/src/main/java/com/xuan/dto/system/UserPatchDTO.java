package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import lombok.Getter;
import lombok.Setter;

/**
 * 账号更新参数类，只修改本次提交的资料、状态和角色，未提交的字段保留原值。
 */
@Getter
public class UserPatchDTO extends UserFormDTO {

    /**
     * 仅实际换绑时使用的新邮箱验证码
     */
    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @Setter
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
}
