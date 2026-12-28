package com.xuan.vo.system;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 返回新增或修改后的菜单配置和关联权限。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuVO {

    /**
     * 菜单 ID
     */
    private Long menuId;

    /**
     * 父节点 ID，根节点为空
     */
    private Long parentId;

    /**
     * 菜单编码
     */
    private String menuCode;

    /**
     * 菜单名称
     */
    private String menuName;

    /**
     * 节点类型，D 目录、M 页面、B 按钮
     */
    private String menuType;

    /**
     * 前端路由名
     */
    private String routeName;

    /**
     * 路由路径
     */
    private String path;

    /**
     * 前端组件注册键
     */
    private String component;

    /**
     * 图标标识
     */
    private String icon;

    /**
     * 关联权限 ID
     */
    private Long permissionId;

    /**
     * 同级展示顺序
     */
    private Integer sortOrder;

    /**
     * 导航展示状态，0 隐藏，1 显示，隐藏不影响授权
     */
    private Integer isVisible;

    /**
     * 是否缓存页面
     */
    private Integer keepAlive;

    /**
     * 菜单状态，0停用，1启用
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
