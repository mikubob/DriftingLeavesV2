package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuan.utils.IdUtil;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Set;

/**
 * 菜单编辑参数类，接收完整的菜单资料，编辑时不允许更改菜单编码。
 */
@Data
public class MenuUpdateDTO {

    /**
     * 与管理网页的页面注册表和菜单图标选项同步，目录单独使用 Layout。
     */
    private static final Set<String> PAGE_COMPONENTS = Set.of(
            "content/article/index", "content/category/index", "content/tag/index", "content/comment/index",
            "content/link/index", "content/file/index", "content/message/index", "content/music/index",
            "content/rss/index", "system/user/index", "system/role/index", "system/menu/index",
            "system/permission/index", "system/config/index", "system/log/index", "home/profile/index",
            "home/social/index", "cv/experience/index", "cv/skill/index", "statistics/overview/index",
            "statistics/visitor/index", "statistics/view/index");
    private static final Set<String> ICONS = Set.of("document", "folder", "tag", "chat", "link", "picture",
            "music", "mail", "user", "lock", "menu", "key", "setting", "home", "chart");

    /**
     * 父节点ID，根级为空
     */
    private final Long parentId;

    /**
     * 菜单名称
     */
    @NotBlank
    @Size(max = 64)
    private String menuName;

    /**
     * 节点类型，D 目录、M 页面、B 按钮
     */
    @NotNull
    @Pattern(regexp = "[DMB]")
    private String menuType;

    /**
     * 前端路由名
     */
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]{0,63}")
    private final String routeName;

    /**
     * 站内路由路径
     */
    @Pattern(regexp = "/(?!/)[A-Za-z0-9/_-]{0,254}")
    private final String path;

    /**
     * 前端组件注册键
     */
    private final String component;

    /**
     * 菜单图标键
     */
    private final String icon;

    /**
     * 页面或按钮对应的权限ID
     */
    private final Long permissionId;

    /**
     * 同级排序值
     */
    @NotNull
    private Integer sortOrder;

    /**
     * 导航展示状态，0 隐藏，1 显示，隐藏不影响授权
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isVisible;

    /**
     * 是否缓存页面
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer keepAlive;

    /**
     * 菜单状态，0 停用、1 启用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 完整保存时，可空字段也要显式提交。
     *
     * @param parentId 父节点 ID，根级传 null
     * @param routeName 路由名，按钮传 null
     * @param path 路由路径，按钮传 null
     * @param component 组件键，按钮传 null
     * @param icon 图标键，可为 null
     * @param permissionId 关联权限 ID，目录传 null
     */
    @JsonCreator
    public MenuUpdateDTO(
            @JsonProperty(value = "parentId", required = true) String parentId,
            @JsonProperty(value = "routeName", required = true) String routeName,
            @JsonProperty(value = "path", required = true) String path,
            @JsonProperty(value = "component", required = true) String component,
            @JsonProperty(value = "icon", required = true) String icon,
            @JsonProperty(value = "permissionId", required = true) String permissionId) {
        this.parentId = parentId == null ? null : IdUtil.parseId(parentId);
        this.routeName = routeName;
        this.path = path;
        this.component = component;
        this.icon = icon;
        this.permissionId = permissionId == null ? null : IdUtil.parseId(permissionId);
    }

    /**
     * 去除菜单名称首尾的空白。
     *
     * @param menuName 菜单名称
     */
    public void setMenuName(String menuName) {
        this.menuName = menuName == null ? null : menuName.strip();
    }

    /**
     * 按节点类型核对路由、组件、展示开关和权限字段。
     */
    public void checkFields() {
        // 1. 先按节点类型核对权限、图标和页面缓存设置。
        boolean directory = "D".equals(menuType);
        boolean button = "B".equals(menuType);
        if (directory != (permissionId == null)) {
            throw new IllegalArgumentException("目录不绑定权限，页面和按钮必须绑定权限");
        }
        if (icon != null && !ICONS.contains(icon)) {
            throw new IllegalArgumentException("菜单图标未注册");
        }
        if (!"M".equals(menuType) && keepAlive != 0) {
            throw new IllegalArgumentException("仅页面可缓存");
        }

        // 2. 按钮不参与页面路由，检查挂载和显示设置后即可返回。
        if (button) {
            if (parentId == null || isVisible != 0 || routeName != null
                    || path != null || component != null) {
                throw new IllegalArgumentException("按钮必须挂在页面下，隐藏且不配置路由");
            }
            return;
        }

        // 3. 目录和页面必须提供完整路由，并使用对应的已注册组件。
        if (routeName == null || path == null || component == null) {
            throw new IllegalArgumentException("请提供路由名、路径和组件");
        }
        if (directory ? !"Layout".equals(component) : !PAGE_COMPONENTS.contains(component)) {
            throw new IllegalArgumentException("请使用对应类型的已注册组件");
        }
    }
}
