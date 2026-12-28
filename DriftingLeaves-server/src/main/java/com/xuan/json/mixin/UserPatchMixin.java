package com.xuan.json.mixin;

import com.xuan.json.deserializer.EmailCodeDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 本人和后台换绑都要先核对权限和新邮箱，再判断验证码是否有效。
 */
public interface UserPatchMixin {

    /**
     * 换绑码只接受原始字符串，其他输入都不能用于消费验证码。
     *
     * @param emailCode 新邮箱验证码
     */
    @JsonDeserialize(using = EmailCodeDeserializer.class)
    void setEmailCode(String emailCode);
}
