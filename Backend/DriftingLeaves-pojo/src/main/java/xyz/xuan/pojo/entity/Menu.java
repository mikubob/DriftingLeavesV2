package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 后台菜单
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class Menu extends BaseEntity {

    // 菜单 ID
    private Long id;

    // 菜单标题
    private String title;

    // 图标名称
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String icon;

    // 前端路由路径
    private String path;

    // 页面组件
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String component;

    // 重定向路由
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String redirect;

    // 固定页签，1 是，0 否
    private Integer affix;

    // 父菜单 ID，顶层为空
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long parentId;

    // 路由名称，用于页面缓存和按名称跳转
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    // 在导航中隐藏，1 是，0 否
    private Integer hideInMenu;

    // iframe 加载地址或外链地址
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String url;

    // 隐藏面包屑，1 是，0 否
    private Integer hideInBreadcrumb;

    // 隐藏子菜单，1 是，0 否
    private Integer hideChildrenInMenu;

    // 缓存页面，1 是，0 否
    private Integer keepAlive;

    // 外链打开方式，非外链菜单为空
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String target;

    // 菜单禁用，1 是，0 否
    private Integer isDisable;

    // 同级显示顺序，数值越小越靠前
    private Integer orderNum;
}
