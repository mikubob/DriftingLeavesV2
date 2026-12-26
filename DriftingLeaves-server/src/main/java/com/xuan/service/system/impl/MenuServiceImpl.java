package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.system.MenuCreateDTO;
import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.entity.SysMenu;
import com.xuan.entity.SysRoleMenu;
import com.xuan.mapper.MenuMapper;
import com.xuan.mapper.PermissionMapper;
import com.xuan.mapper.RoleMenuMapper;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.service.system.IMenuService;
import com.xuan.vo.system.MenuNodeVO;
import com.xuan.vo.system.MenuVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 后台菜单服务实现类。
 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl extends ServiceImpl<MenuMapper, SysMenu> implements IMenuService {

    /** 与管理网页的页面注册表和菜单图标选项同步，目录单独使用 Layout。 */
    private static final Set<String> PAGE_COMPONENTS = Set.of(
            "content/article/index", "content/category/index", "content/tag/index", "content/comment/index",
            "content/link/index", "content/file/index", "content/message/index", "content/music/index",
            "content/rss/index", "system/user/index", "system/role/index", "system/menu/index",
            "system/permission/index", "system/config/index", "system/log/index", "home/profile/index",
            "home/social/index", "cv/experience/index", "cv/skill/index", "statistics/overview/index",
            "statistics/visitor/index", "statistics/view/index");
    private static final Set<String> ICONS = Set.of("document", "folder", "tag", "chat", "link", "picture",
            "music", "mail", "user", "lock", "menu", "key", "setting", "home", "chart");

    private final PermissionMapper permissionMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final AdminGuard adminGuard;
    private final Clock clock;

    /**
     * 查询后台维护用的菜单树或指定节点。
     *
     * @param id 菜单 ID，为空时查询整棵树
     * @return 包含隐藏和停用菜单的节点列表
     */
    @Override
    public List<MenuNodeVO> tree(Long id) {
        List<MenuNodeVO> nodes = baseMapper.listMenus(id);
        if (id != null) {
            // 详情只返回命中的节点，保留原父级 ID，不展开子树。
            nodes.forEach(this::convertTime);
            return nodes;
        }
        return buildTree(nodes);
    }

    /**
     * 查询后台账号可用的菜单树。
     *
     * @param userId 当前用户 ID
     * @param permissions 当前账号的有效权限码
     * @return 具有完整授权路径的菜单树
     */
    @Override
    public List<MenuNodeVO> grantedTree(Long userId, Set<String> permissions) {
        // 1. 先查角色分到的菜单。目录只做分组，页面和按钮还要检查对应的操作权限。
        List<MenuNodeVO> nodes = baseMapper.listGrantedMenus(userId).stream()
                .filter(node -> "D".equals(node.getMenuType()) || (node.getPermissionCode() != null
                        && permissions.contains(node.getPermissionCode())))
                .toList();

        // 2. 把通过检查的节点拼成树。上级被过滤掉时，下级也不会单独显示。
        return buildTree(nodes);
    }

    /**
     * 先建立索引再挂接子节点，避免子节点排序值小于父节点时丢失。
     *
     * @param nodes 按排序值、主键升序查询的节点
     * @return 仅包含完整父链的菜单树
     */
    private List<MenuNodeVO> buildTree(List<MenuNodeVO> nodes) {
        // 1. 先把所有节点按 ID 存好。即使子菜单排在前面，也能找到它的上级。
        Map<Long, MenuNodeVO> index = new HashMap<>();
        for (MenuNodeVO node : nodes) {
            convertTime(node);
            index.put(node.getMenuId(), node);
        }

        // 2. 根节点直接返回，其他节点挂到上级下面。找不到上级的分支不展示。
        List<MenuNodeVO> roots = new ArrayList<>();
        for (MenuNodeVO node : nodes) {
            if (node.getParentId() == null) {
                roots.add(node);
            } else if (index.containsKey(node.getParentId())) {
                index.get(node.getParentId()).getChildren().add(node);
            }
        }
        return roots;
    }

    /**
     * 新增菜单，不自动授权。
     *
     * @param createDTO 新增菜单参数
     * @return 新增的菜单
     */
    @Override
    @Transactional
    public MenuVO create(MenuCreateDTO createDTO) {
        // 1. 先核对权限引用和父级，再由唯一索引保证编码、路由名和路径不重复。
        checkMenu(null, createDTO);
        SysMenu menu = SysMenu.builder()
                .menuCode(createDTO.getMenuCode())
                .parentId(createDTO.getParentId())
                .menuName(createDTO.getMenuName())
                .menuType(createDTO.getMenuType())
                .routeName(createDTO.getRouteName())
                .path(createDTO.getPath())
                .component(createDTO.getComponent())
                .icon(createDTO.getIcon())
                .permissionId(createDTO.getPermissionId())
                .sortOrder(createDTO.getSortOrder())
                .isVisible(createDTO.getIsVisible())
                .keepAlive(createDTO.getKeepAlive())
                .status(createDTO.getStatus())
                .build();

        // 2. 仅新增节点，角色菜单和操作授权均保留原状。
        save(menu);
        return toMenu(menu);
    }

    /**
     * 修改菜单资料及状态，保留菜单编码。
     *
     * @param menuId 菜单 ID
     * @param updateDTO 菜单资料
     * @return 修改后的菜单
     */
    @Override
    @Transactional
    public MenuVO update(Long menuId, MenuUpdateDTO updateDTO) {
        // 1. 移动菜单或修改类型时，既要看新上级，也要看原来的子菜单。
        checkMenu(menuId, updateDTO);

        // 2. 允许写入 null，菜单移回最外层时才能清掉原来的上级 ID。
        baseMapper.update(new SysMenu(), new LambdaUpdateWrapper<SysMenu>()
                .eq(SysMenu::getMenuId, menuId)
                .set(SysMenu::getParentId, updateDTO.getParentId())
                .set(SysMenu::getMenuName, updateDTO.getMenuName())
                .set(SysMenu::getMenuType, updateDTO.getMenuType())
                .set(SysMenu::getRouteName, updateDTO.getRouteName())
                .set(SysMenu::getPath, updateDTO.getPath())
                .set(SysMenu::getComponent, updateDTO.getComponent())
                .set(SysMenu::getIcon, updateDTO.getIcon())
                .set(SysMenu::getPermissionId, updateDTO.getPermissionId())
                .set(SysMenu::getSortOrder, updateDTO.getSortOrder())
                .set(SysMenu::getIsVisible, updateDTO.getIsVisible())
                .set(SysMenu::getKeepAlive, updateDTO.getKeepAlive())
                .set(SysMenu::getStatus, updateDTO.getStatus()));
        return toMenu(getById(menuId));
    }

    /**
     * 批量启停菜单。
     *
     * @param ids 菜单 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional
    public void changeStatus(List<Long> ids, Integer status) {
        // 只改所选节点，重新启用上级时恢复各子节点原有的展示状态。
        checkTargets(ids);
        baseMapper.update(SysMenu.builder().status(status).build(), new LambdaUpdateWrapper<SysMenu>()
                .in(SysMenu::getMenuId, ids)
                .ne(SysMenu::getStatus, status));
    }

    /**
     * 保存同级菜单的完整顺序。
     *
     * @param parentId 父节点 ID，根级为空
     * @param ids 按目标顺序排列的全部同级菜单 ID
     */
    @Override
    @Transactional
    public void reorder(Long parentId, List<Long> ids) {
        // 1. 先锁定上级菜单。最外层菜单没有上级，直接查同级节点。
        adminGuard.lockRecoveryPermissions();
        if (parentId != null && baseMapper.selectIdsForUpdate(List.of(parentId)).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "父菜单不存在");
        }

        // 2. 必须提交这一层的全部菜单，隐藏和停用的也算，防止漏排。
        List<Long> siblings = baseMapper.selectSiblingIdsForUpdate(parentId);
        if (siblings.size() != ids.size() || !new HashSet<>(ids).containsAll(siblings)) {
            throw new IllegalArgumentException("请提交全部同级菜单的 ID，每个 ID 仅出现一次");
        }

        // 3. 即使顺序没变，原来的序号也可能有空缺，统一从 0 重新编号。
        baseMapper.updateOrder(ids);
    }

    /**
     * 删除叶子菜单及角色菜单关联。
     *
     * @param ids 菜单 ID 列表
     */
    @Override
    @Transactional
    public void delete(List<Long> ids) {
        // 1. 按删除前的结构检查叶子，父子一起提交也不能绕过。
        checkTargets(ids);
        if (baseMapper.selectChildForUpdate(ids) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先删除子菜单");
        }

        // 2. 清除角色菜单关系，不删除权限字典或角色的独立操作授权。
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().in(SysRoleMenu::getMenuId, ids));
        removeByIds(ids);
    }

    /**
     * 批量写入前核对整批目标。
     *
     * @param ids 菜单 ID 列表
     */
    private void checkTargets(List<Long> ids) {
        adminGuard.lockRecoveryPermissions();
        if (baseMapper.selectIdsForUpdate(ids).size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单不存在");
        }
    }

    /**
     * 校验菜单资料、权限引用及调整后的父子关系。
     *
     * @param menuId 编辑的菜单 ID，新增时为空
     * @param form 菜单资料
     */
    private void checkMenu(Long menuId, MenuUpdateDTO form) {
        // 1. 先检查表单，再按权限删除时的顺序加锁，防止刚选好的权限被删掉。
        checkFields(form);
        adminGuard.lockRecoveryPermissions();
        if (form.getPermissionId() != null
                && permissionMapper.selectForUpdate(List.of(form.getPermissionId())).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "关联权限不存在");
        }

        // 2. 锁住菜单结构，避免两个人同时移动菜单，把两个节点互相设成上级。
        Map<Long, SysMenu> menus = baseMapper.selectStructureForUpdate();
        if (menuId != null && !menus.containsKey(menuId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单不存在");
        }

        // 3. 从新上级一直往上找。遇到自己或重复节点，就说明这条路径有循环。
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

        // 4. 修改类型后，原来的子菜单也要能挂在这里，隐藏和停用的都要检查。
        if (menuId != null && menus.values().stream().anyMatch(child -> menuId.equals(child.getParentId())
                && !canContain(form.getMenuType(), child.getMenuType()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "现有子菜单与目标类型不匹配");
        }
    }

    /**
     * 目录可包含目录或页面，页面只能包含按钮。
     *
     * @param parent 父节点类型
     * @param child 子节点类型
     * @return 能否建立此父子关系
     */
    private boolean canContain(String parent, String child) {
        return "B".equals(child) ? "M".equals(parent) : "D".equals(parent);
    }

    /**
     * 按节点类型核对路由、组件、展示开关和权限字段。
     *
     * @param form 菜单资料
     */
    private void checkFields(MenuUpdateDTO form) {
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
        if (button) {
            if (form.getParentId() == null || form.getIsVisible() != 0 || form.getRouteName() != null
                    || form.getPath() != null || form.getComponent() != null) {
                throw new IllegalArgumentException("按钮必须挂在页面下，隐藏且不配置路由");
            }
            return;
        }
        if (form.getRouteName() == null || form.getPath() == null || form.getComponent() == null) {
            throw new IllegalArgumentException("请提供路由名、路径和组件");
        }
        if (directory ? !"Layout".equals(form.getComponent()) : !PAGE_COMPONENTS.contains(form.getComponent())) {
            throw new IllegalArgumentException("请使用对应类型的已注册组件");
        }
    }

    /**
     * 组装保存结果，不返回树节点的权限码和子节点。
     *
     * @param menu 菜单实体
     * @return 菜单资料
     */
    private MenuVO toMenu(SysMenu menu) {
        MenuVO result = MenuVO.builder()
                .menuId(menu.getMenuId())
                .menuCode(menu.getMenuCode())
                .parentId(menu.getParentId())
                .menuName(menu.getMenuName())
                .menuType(menu.getMenuType())
                .routeName(menu.getRouteName())
                .path(menu.getPath())
                .component(menu.getComponent())
                .icon(menu.getIcon())
                .permissionId(menu.getPermissionId())
                .sortOrder(menu.getSortOrder())
                .isVisible(menu.getIsVisible())
                .keepAlive(menu.getKeepAlive())
                .status(menu.getStatus())
                .createTime(menu.getCreateTime())
                .updateTime(menu.getUpdateTime())
                .build();
        convertTime(result);
        return result;
    }

    /**
     * 菜单查询和保存结果统一按数据库时区还原为 UTC 毫秒时间。
     *
     * @param menu 菜单资料或树节点
     */
    private void convertTime(MenuVO menu) {
        menu.setCreateTime(utc(menu.getCreateTime()));
        menu.setUpdateTime(utc(menu.getUpdateTime()));
    }

    /**
     * 数据库时间按配置的连接时区转换。
     *
     * @param time 数据库时间
     * @return 对应的 UTC 时间
     */
    private LocalDateTime utc(LocalDateTime time) {
        return time == null ? null : time.atZone(clock.getZone()).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
