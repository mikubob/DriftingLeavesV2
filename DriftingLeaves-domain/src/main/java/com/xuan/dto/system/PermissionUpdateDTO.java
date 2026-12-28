package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 权限编辑参数类，更新权限资料和启停状态，保留原权限码。
 */
@Data
public class PermissionUpdateDTO {

    /**
     * 权限显示名称
     */
    @NotBlank
    @Size(max = 64)
    @JsonSetter(nulls = Nulls.FAIL)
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
     * 权限状态，0 停用、1 启用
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
    public PermissionUpdateDTO(@JsonProperty(value = "description", required = true) String description) {
        this.description = description != null && !description.isBlank() ? description.strip() : null;
    }

    /**
     * 设置权限显示名称。
     *
     * @param permissionName 权限名称
     */
    public void setPermissionName(String permissionName) {
        this.permissionName = permissionName.strip();
    }
}
