package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增角色参数类，创建角色时只接收基本资料，权限和菜单另行分配。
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
    @JsonSetter(nulls = Nulls.FAIL)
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
    @JsonSetter(nulls = Nulls.FAIL)
    private String dataScope = "SELF";

    /**
     * 角色状态，0 停用、1 启用
     */
    @Min(0)
    @Max(1)
    @JsonSetter(nulls = Nulls.FAIL)
    private Integer status = 1;

    /**
     * 去除角色名称首尾空白。
     *
     * @param roleName 角色名称
     */
    public void setRoleName(String roleName) {
        this.roleName = roleName.strip();
    }

    /**
     * 设置角色说明。
     *
     * @param description 角色说明，可为空
     */
    public void setDescription(String description) {
        this.description = description != null && !description.isBlank() ? description.strip() : null;
    }
}
