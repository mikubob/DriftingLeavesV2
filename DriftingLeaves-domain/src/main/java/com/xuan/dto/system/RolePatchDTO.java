package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.xuan.dto.IdListDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 角色更新参数类，按提交的字段修改角色资料和授权，未提交的字段保留原值。
 */
@Getter
public class RolePatchDTO {

    /**
     * 权限和菜单分别计数，自动补齐的上级菜单也占名额
     */
    public static final int MAX_GRANTS = 1000;

    /**
     * 角色显示名称
     */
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
    @Setter
    private String dataScope;

    /**
     * 角色状态，0 停用、1 启用
     */
    @Min(0)
    @Max(1)
    @JsonSetter(nulls = Nulls.FAIL)
    @Setter
    private Integer status;

    /**
     * 是否提交角色说明，未提交时保留原说明，显式传入 null时清空
     */
    @Getter(AccessLevel.NONE)
    private boolean descriptionSubmitted;

    /**
     * 完整的操作权限，空数组表示清空
     */
    @Size(max = MAX_GRANTS)
    private List<Long> permissionIds;

    /**
     * 选中的菜单，保存时补齐祖先节点
     */
    @Size(max = MAX_GRANTS)
    private List<Long> menuIds;

    /**
     * 判断是否需要写入说明，包括显式清空。
     *
     * @return 是否提交了说明
     */
    public boolean hasDescription() {
        return descriptionSubmitted;
    }

    /**
     * 按提交字段判断是否需要角色修改权限。
     *
     * @return 是否提交了资料、范围或状态
     */
    public boolean hasProfile() {
        return roleName != null || descriptionSubmitted || dataScope != null || status != null;
    }

    /**
     * 判断这次是否涉及分配权限或菜单。
     *
     * @return 是否提交了任一授权数组
     */
    public boolean hasGrants() {
        return permissionIds != null || menuIds != null;
    }

    /**
     * 设置角色的完整权限集合。
     *
     * @param permissionIds 权限 ID 字符串列表
     */
    public void setPermissionIds(List<String> permissionIds) {
        this.permissionIds = IdListDTO.parseIds(permissionIds);
    }

    /**
     * 设置角色的完整菜单集合。
     *
     * @param menuIds 菜单 ID 字符串列表
     */
    public void setMenuIds(List<String> menuIds) {
        this.menuIds = IdListDTO.parseIds(menuIds);
    }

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
        descriptionSubmitted = true;
        this.description = description != null && !description.isBlank() ? description.strip() : null;
    }
}
