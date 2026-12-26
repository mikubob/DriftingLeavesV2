package com.xuan.vo.system;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 后台角色详情，包含已保存的权限和菜单关联。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleVO extends RoleSummaryVO {

    /** 直接获授的权限 ID 列表。 */
    private List<String> permissionIds;

    /** 包含祖先节点的菜单 ID 列表。 */
    private List<String> menuIds;
}
