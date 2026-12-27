package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 新增角色参数类 - 创建角色时只接收基本资料，权限和菜单另行分配。
 * </p>
 */
@Data
public class RoleCreateDTO {

    /**
     * 创建后不可修改的角色码
     */
    @NotBlank
    @Pattern(regexp = "[a-z][a-z0-9_]{0,63}")
    private String roleCode;

    /**
     * 角色显示名称
     */
    @NotBlank
    @Size(min = 1, max = 64)
    private String roleName;

    /**
     * 角色说明，传 null 或空白文本清空
     */
    @Size(max = 255)
    private String description;

    /**
     * 数据范围，SELF 本人、ALL 全部
     */
    @Pattern(regexp = "SELF|ALL")
    private String dataScope = "SELF";

    /**
     * 角色状态，0停用、1启用
     */
    @Min(0)
    @Max(1)
    private Integer status = 1;

    /**
     * 保留原始角色码，避免非文本值被转换成合法编码。
     *
     * @param roleCode 角色码
     */
    public void setRoleCode(Object roleCode) {
        if (!(roleCode instanceof String code)) {
            throw new IllegalArgumentException("角色码必须为文本");
        }
        this.roleCode = code;
    }

    /**
     * 去除角色名称首尾空白。
     *
     * @param roleName 角色名称
     */
    public void setRoleName(Object roleName) {
        if (!(roleName instanceof String name)) {
            throw new IllegalArgumentException("角色名称必须为文本");
        }
        this.roleName = name.strip();
    }

    /**
     * 设置角色说明。
     *
     * @param description 角色说明，可为空
     */
    public void setDescription(Object description) {
        if (description != null && !(description instanceof String)) {
            throw new IllegalArgumentException("角色说明必须为文本");
        }
        this.description = description instanceof String text && !text.isBlank() ? text.strip() : null;
    }

    /**
     * 设置角色数据范围。
     *
     * @param dataScope 数据范围
     */
    public void setDataScope(Object dataScope) {
        if (!(dataScope instanceof String scope)) {
            throw new IllegalArgumentException("数据范围必须为文本");
        }
        this.dataScope = scope;
    }

    /**
     * 设置角色状态。
     *
     * @param status 角色状态，0 停用、1 启用
     */
    public void setStatus(Object status) {
        if (!(status instanceof Integer value)) {
            throw new IllegalArgumentException("角色状态必须为整数");
        }
        this.status = value;
    }

    /**
     * 拒绝请求体中未声明的字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
