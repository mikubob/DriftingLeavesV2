package com.xuan.vo.system;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 在角色摘要中补充已保存的权限和菜单关联。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleVO extends RoleSummaryVO {

    /**
     * 角色直接获授的权限 ID 列表
     */
    private List<Long> permissionIds;

    /**
     * 角色关联的菜单 ID 列表，包含祖先节点
     */
    private List<Long> menuIds;
}
