package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 描述后台目录、页面和按钮之间的层级关系。
 * 树环和跨层级规则由应用写入时校验。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class SysMenu extends BaseEntity {

    /**
     * 主键，菜单 ID
     */
    @TableId(value = "menu_id", type = IdType.AUTO)
    private Long menuId;

    /**
     * 根节点NULL；父节点必须为目录或页面
     */
    private Long parentId;

    /**
     * 唯一菜单编码，供前端及授权配置识别
     */
    private String menuCode;

    /**
     * 菜单显示名称
     */
    private String menuName;

    /**
     * D目录 M页面 B按钮
     */
    private String menuType;

    /**
     * Vue路由名，目录/页面唯一
     */
    private String routeName;

    /**
     * 前端路由，非后端接口URL
     */
    private String path;

    /**
     * 前端组件注册键；仅允许前端白名单组件
     */
    private String component;

    /**
     * 菜单图标标识，由前端图标库解析
     */
    private String icon;

    /**
     * 页面访问/按钮所需权限；目录可为空
     */
    private Long permissionId;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0不在导航显示 1显示；隐藏不等于撤权
     */
    private Integer isVisible;

    /**
     * 是否缓存页面组件：0否 1是
     */
    private Integer keepAlive;

    /**
     * 0禁用 1启用；禁用目录时不返回整棵子树
     */
    private Integer status;

    /**
     * 目录下可以放目录或页面，页面下只能放按钮。
     *
     * @param parentType 父节点类型
     * @param childType 子节点类型
     * @return 两个节点能否建立父子关系
     */
    public static boolean canContain(String parentType, String childType) {
        return switch (childType) {
            case "D", "M" -> "D".equals(parentType);
            case "B" -> "M".equals(parentType);
            default -> false;
        };
    }
}
