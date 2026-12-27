package com.xuan.vo.system;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * <p>
 * 角色详情视图类 - 在角色摘要中补充已保存的权限和菜单关联。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleVO extends RoleSummaryVO {

    /**
     * 角色直接获授的权限ID列表
     */
    private List<String> permissionIds;

    /**
     * 角色关联的菜单ID列表，包含祖先节点
     */
    private List<String> menuIds;
}
