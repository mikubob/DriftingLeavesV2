package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台菜单详情
 */
@Data
public class MenuVO {

    // 菜单 ID
    private Long id;

    // 菜单标题
    private String title;

    // 菜单图标
    private String icon;

    // 前端路由路径
    private String path;

    // 页面组件
    private String component;

    // 重定向路径
    private String redirect;

    // 是否固定页签，1 是，0 否
    private Integer affix;

    // 父菜单 ID，顶层菜单为空
    private Long parentId;

    // 路由名称，用于页面缓存和跳转
    private String name;

    // 是否隐藏导航项，1 是，0 否
    private Integer hideInMenu;

    // 内嵌页面或外链地址
    private String url;

    // 是否隐藏面包屑，1 是，0 否
    private Integer hideInBreadcrumb;

    // 是否隐藏子菜单，1 是，0 否
    private Integer hideChildrenInMenu;

    // 是否缓存页面，1 是，0 否
    private Integer keepAlive;

    // 外链打开方式，非外链菜单为空
    private String target;

    // 同级菜单的显示顺序，数值越小越靠前
    private Integer orderNum;

    // 是否禁用，1 是，0 否
    private Integer isDisable;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;

}
