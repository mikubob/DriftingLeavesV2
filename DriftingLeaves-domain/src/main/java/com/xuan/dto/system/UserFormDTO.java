package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.auth.EmailCodeDTO;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;

import java.util.List;

/**
 * <p>
 * 账号资料参数类 - 复用新增和编辑账号时的资料校验与角色选择规则。
 * </p>
 */
@Getter
public abstract class UserFormDTO {

    /**
     * 账号昵称
     */
    @Size(min = 1, max = 64)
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
     * 账号状态，0停用、1启用
     */
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 本次选中的全部角色，编辑时省略则保留原角色，空数组表示清空
     */
    @Size(max = 100)
    private List<Long> roleIds;

    /**
     * 是否提交邮箱，用于区分未修改和显式传入null
     */
    @Getter(AccessLevel.NONE)
    private boolean emailSubmitted;

    /**
     * 是否提交头像，未提交时保留原头像，显式传入null时清空
     */
    @Getter(AccessLevel.NONE)
    private boolean avatarSubmitted;

    /**
     * 是否提交简介，未提交时保留原简介，显式传入null时清空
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
    public void setNickname(Object nickname) {
        if (!(nickname instanceof String value)) {
            throw new IllegalArgumentException("昵称必须为文本");
        }
        this.nickname = value.strip();
    }

    /**
     * 沿用登录时的邮箱格式。账号已经绑定邮箱时，保存前还会检查是否被清空。
     *
     * @param email 原始邮箱
     */
    public void setEmail(Object email) {
        emailSubmitted = true;
        this.email = EmailCodeDTO.normalize(optionalText(email));
    }

    /**
     * 设置或清空头像。
     *
     * @param avatar 头像地址
     */
    public void setAvatar(Object avatar) {
        avatarSubmitted = true;
        this.avatar = optionalText(avatar);
    }

    /**
     * 设置或清空简介。
     *
     * @param intro 个人简介
     */
    public void setIntro(Object intro) {
        introSubmitted = true;
        this.intro = optionalText(intro);
    }

    /**
     * 可空文本拒绝其他类型，空白文本按清空处理。
     *
     * @param value 提交值
     * @return 去除首尾空白的文本或 null
     */
    private String optionalText(Object value) {
        if (value != null && !(value instanceof String)) {
            throw new IllegalArgumentException("请提交文本");
        }
        return value instanceof String text && !text.isBlank() ? text.strip() : null;
    }

    /**
     * 设置账号状态。
     *
     * @param status 整数状态
     */
    public void setStatus(Object status) {
        if (!(status instanceof Integer value)) {
            throw new IllegalArgumentException("账号状态必须为整数");
        }
        this.status = value;
    }

    /**
     * 设置完整角色集合。
     *
     * @param roleIds 不重复的角色 ID 字符串列表
     */
    public void setRoleIds(List<?> roleIds) {
        this.roleIds = IdListDTO.parseIds(roleIds);
    }

    /**
     * 拒绝只读字段及未声明的请求字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
