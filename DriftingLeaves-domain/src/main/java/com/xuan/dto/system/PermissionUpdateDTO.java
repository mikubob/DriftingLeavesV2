package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 权限编辑参数类 - 更新权限资料和启停状态，保留原权限码。
 * </p>
 */
@Data
public class PermissionUpdateDTO {

    /**
     * 权限显示名称
     */
    @NotBlank
    @Size(max = 64)
    private String permissionName;

    /**
     * 所属业务模块
     */
    @NotBlank
    @Pattern(regexp = "[a-z][a-z0-9_]{0,31}")
    private String module;

    /**
     * 权限说明，传 null 可清空
     */
    @Size(max = 255)
    private String description;

    /**
     * 权限状态，0停用、1启用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 完整保存时须显式提交说明，空白文本按 null 处理。
     *
     * @param description 权限说明
     */
    @JsonCreator
    public PermissionUpdateDTO(@JsonProperty(value = "description", required = true) Object description) {
        if (description != null && !(description instanceof String)) {
            throw new IllegalArgumentException("权限说明必须为文本");
        }
        this.description = description instanceof String text && !text.isBlank() ? text.strip() : null;
    }

    /**
     * 设置权限显示名称。
     *
     * @param permissionName 权限名称
     */
    public void setPermissionName(Object permissionName) {
        if (!(permissionName instanceof String name)) {
            throw new IllegalArgumentException("权限名称必须为文本");
        }
        this.permissionName = name.strip();
    }

    /**
     * 设置所属模块，避免将布尔值转换为模块名。
     *
     * @param module 所属模块
     */
    public void setModule(Object module) {
        if (!(module instanceof String name)) {
            throw new IllegalArgumentException("所属模块必须为文本");
        }
        this.module = name;
    }

    /**
     * 设置权限状态。
     *
     * @param status 权限状态，0 停用、1 启用
     */
    public void setStatus(Object status) {
        if (!(status instanceof Integer value)) {
            throw new IllegalArgumentException("权限状态必须为整数");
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
