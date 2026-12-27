package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * <p>
 * 菜单资料视图类 - 返回新增或修改后的菜单配置和关联权限。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuVO {

    /**
     * 菜单ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long menuId;

    /**
     * 父节点ID，根节点为空
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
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
     * 关联权限ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long permissionId;

    /**
     * 同级展示顺序
     */
    private Integer sortOrder;

    /**
     * 是否在导航显示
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
