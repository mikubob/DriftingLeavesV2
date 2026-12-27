package com.xuan.validator.system;

import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.entity.system.SysMenu;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 校验菜单表单和层级，供菜单维护和角色授权共用。
 */
@Component
public class MenuValidator {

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
     * 按节点类型核对路由、组件、展示开关和权限字段。
     *
     * @param form 菜单资料
     */
    public void checkFields(MenuUpdateDTO form) {
        // 1. 先按节点类型核对权限、图标和页面缓存设置。
        boolean directory = "D".equals(form.getMenuType());
        boolean button = "B".equals(form.getMenuType());
        if (directory ? form.getPermissionId() != null : form.getPermissionId() == null) {
            throw new IllegalArgumentException("目录不绑定权限，页面和按钮必须绑定权限");
        }
        if (form.getIcon() != null && !ICONS.contains(form.getIcon())) {
            throw new IllegalArgumentException("菜单图标未注册");
        }
        if (!"M".equals(form.getMenuType()) && form.getKeepAlive() != 0) {
            throw new IllegalArgumentException("仅页面可缓存");
        }

        // 2. 按钮不参与页面路由，检查挂载和显示设置后即可返回。
        if (button) {
            if (form.getParentId() == null || form.getIsVisible() != 0 || form.getRouteName() != null
                    || form.getPath() != null || form.getComponent() != null) {
                throw new IllegalArgumentException("按钮必须挂在页面下，隐藏且不配置路由");
            }
            return;
        }

        // 3. 目录和页面必须提供完整路由，并使用对应的已注册组件。
        if (form.getRouteName() == null || form.getPath() == null || form.getComponent() == null) {
            throw new IllegalArgumentException("请提供路由名、路径和组件");
        }
        if (directory ? !"Layout".equals(form.getComponent()) : !PAGE_COMPONENTS.contains(form.getComponent())) {
            throw new IllegalArgumentException("请使用对应类型的已注册组件");
        }
    }

    /**
     * 在已锁定的菜单树上检查新上级和现有子节点。
     *
     * @param menuId 编辑的菜单 ID，新增时为空
     * @param form 本次提交的菜单资料
     * @param menus 按 ID 索引的全部菜单，包含隐藏和停用的节点
     */
    public void checkStructure(Long menuId, MenuUpdateDTO form, Map<Long, SysMenu> menus) {
        // 1. 从新上级一直往上找。遇到自己或重复节点，就说明这条路径有循环。
        Long parentId = form.getParentId();
        Set<Long> visited = new HashSet<>();
        while (parentId != null) {
            if (parentId.equals(menuId) || !visited.add(parentId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "菜单不能形成循环");
            }
            SysMenu parent = menus.get(parentId);
            if (parent == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "父菜单不存在");
            }
            if (parentId.equals(form.getParentId()) && !canContain(parent.getMenuType(), form.getMenuType())) {
                throw new IllegalArgumentException("父菜单类型不匹配");
            }
            parentId = parent.getParentId();
        }

        // 2. 修改类型后，原来的子菜单也要能挂在这里，隐藏和停用的都要检查。
        if (menuId != null && menus.values().stream().anyMatch(child -> menuId.equals(child.getParentId())
                && !canContain(form.getMenuType(), child.getMenuType()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "现有子菜单与目标类型不匹配");
        }
    }

    /**
     * 目录下可以放目录或页面，页面下只能放按钮。
     *
     * @param parentType 父节点类型
     * @param childType 子节点类型
     * @return 两个节点能否建立父子关系
     */
    public boolean canContain(String parentType, String childType) {
        return switch (childType) {
            case "D", "M" -> "D".equals(parentType);
            case "B" -> "M".equals(parentType);
            default -> false;
        };
    }
}
