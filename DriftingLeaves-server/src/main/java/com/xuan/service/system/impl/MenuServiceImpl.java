package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.dto.system.MenuCreateDTO;
import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.entity.system.SysPermission;
import com.xuan.entity.system.SysRoleMenu;
import com.xuan.mapper.system.MenuMapper;
import com.xuan.mapper.system.PermissionMapper;
import com.xuan.mapper.system.RoleMenuMapper;
import com.xuan.service.system.IMenuService;
import com.xuan.validator.system.MenuValidator;
import com.xuan.vo.system.MenuNodeVO;
import com.xuan.vo.system.MenuVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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
public class MenuServiceImpl implements IMenuService {

    private final MenuMapper menuMapper;
    private final PermissionMapper permissionMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final MenuValidator menuValidator;

    /**
     * 查询后台维护用的菜单树或指定节点。
     *
     * @param menuId 菜单 ID，为空时查询整棵树
     * @return 包含隐藏和停用菜单的节点列表
     */
    @Override
    public List<MenuNodeVO> getMenuTree(Long menuId) {
        List<MenuNodeVO> nodes = menuMapper.listMenus(menuId);
        if (menuId != null) {
            // 详情只返回命中的节点，保留原父级 ID，不展开子树。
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
    public List<MenuNodeVO> getGrantedMenuTree(Long userId, Set<String> permissions) {
        // 1. 先查角色分到的菜单。目录只做分组，页面和按钮还要检查对应的操作权限。
        List<MenuNodeVO> nodes = menuMapper.listGrantedMenus(userId).stream()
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
     * @param menuCreateDTO 新增菜单参数
     * @return 新增的菜单
     */
    @Override
    @Transactional
    public MenuVO addMenu(MenuCreateDTO menuCreateDTO) {
        // 1. 先核对权限引用和父级，再由唯一索引保证编码、路由名和路径不重复。
        checkMenu(null, menuCreateDTO);
        SysMenu menu = SysMenu.builder()
                .menuCode(menuCreateDTO.getMenuCode())
                .parentId(menuCreateDTO.getParentId())
                .menuName(menuCreateDTO.getMenuName())
                .menuType(menuCreateDTO.getMenuType())
                .routeName(menuCreateDTO.getRouteName())
                .path(menuCreateDTO.getPath())
                .component(menuCreateDTO.getComponent())
                .icon(menuCreateDTO.getIcon())
                .permissionId(menuCreateDTO.getPermissionId())
                .sortOrder(menuCreateDTO.getSortOrder())
                .isVisible(menuCreateDTO.getIsVisible())
                .keepAlive(menuCreateDTO.getKeepAlive())
                .status(menuCreateDTO.getStatus())
                .build();

        // 2. 仅新增节点，角色菜单和操作授权均保留原状。
        menuMapper.insert(menu);
        return toMenu(menu);
    }

    /**
     * 修改菜单资料及状态，保留菜单编码。
     *
     * @param menuId 菜单 ID
     * @param menuUpdateDTO 菜单资料
     * @return 修改后的菜单
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MenuVO updateMenu(Long menuId, MenuUpdateDTO menuUpdateDTO) {
        // 1. 移动菜单或修改类型时，既要看新上级，也要看原来的子菜单。
        checkMenu(menuId, menuUpdateDTO);

        // 2. 允许写入 null，菜单移回最外层时才能清掉原来的上级 ID。
        int updated = menuMapper.update(new SysMenu(), new LambdaUpdateWrapper<SysMenu>()
                .eq(SysMenu::getMenuId, menuId)
                .set(SysMenu::getParentId, menuUpdateDTO.getParentId())
                .set(SysMenu::getMenuName, menuUpdateDTO.getMenuName())
                .set(SysMenu::getMenuType, menuUpdateDTO.getMenuType())
                .set(SysMenu::getRouteName, menuUpdateDTO.getRouteName())
                .set(SysMenu::getPath, menuUpdateDTO.getPath())
                .set(SysMenu::getComponent, menuUpdateDTO.getComponent())
                .set(SysMenu::getIcon, menuUpdateDTO.getIcon())
                .set(SysMenu::getPermissionId, menuUpdateDTO.getPermissionId())
                .set(SysMenu::getSortOrder, menuUpdateDTO.getSortOrder())
                .set(SysMenu::getIsVisible, menuUpdateDTO.getIsVisible())
                .set(SysMenu::getKeepAlive, menuUpdateDTO.getKeepAlive())
                .set(SysMenu::getStatus, menuUpdateDTO.getStatus()));
        if (updated == 0) {
            checkMenuIds(List.of(menuId));
        }
        return toMenu(menuMapper.selectById(menuId));
    }

    /**
     * 批量启停菜单。
     *
     * @param menuIds 菜单 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateMenuStatus(List<Long> menuIds, Integer status) {
        // 1. 只改所选节点，保留子节点各自的展示状态。
        checkMenuIds(menuIds);
        SysMenu change = SysMenu.builder()
                .status(status)
                .build();
        int updated = menuMapper.update(change,
                new LambdaUpdateWrapper<SysMenu>()
                        .in(SysMenu::getMenuId, menuIds)
                        .ne(SysMenu::getStatus, status));

        // 2. 状态相同也会少更新，只有目标缺失时才整批回滚。
        if (updated < menuIds.size()) {
            checkMenuIds(menuIds);
        }
    }

    /**
     * 保存同级菜单的完整顺序。
     *
     * @param parentId 父节点 ID，根级为空
     * @param menuIds 按目标顺序排列的全部同级菜单 ID
     */
    @Override
    @Transactional
    public void updateMenuOrder(Long parentId, List<Long> menuIds) {
        // 1. 先确认上级菜单存在。最外层菜单没有上级，直接查同级节点。
        if (parentId != null && !menuMapper.exists(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getMenuId, parentId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "父菜单不存在");
        }

        // 2. 必须提交这一层的全部菜单，隐藏和停用的也算，防止漏排。
        List<Long> siblingMenuIds = menuMapper.selectObjs(new LambdaQueryWrapper<SysMenu>()
                .select(SysMenu::getMenuId)
                .isNull(parentId == null, SysMenu::getParentId)
                .eq(parentId != null, SysMenu::getParentId, parentId));
        if (menuIds.isEmpty() || siblingMenuIds.size() != menuIds.size()
                || !new HashSet<>(menuIds).containsAll(siblingMenuIds)) {
            throw new IllegalArgumentException("请提交全部同级菜单的 ID，每个 ID 仅出现一次");
        }

        // 3. 即使顺序没变，原来的序号也可能有空缺，统一从 0 重新编号。
        menuMapper.updateMenuOrder(menuIds);
    }

    /**
     * 删除叶子菜单及角色菜单关联。
     *
     * @param menuIds 菜单 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteMenus(List<Long> menuIds) {
        // 1. 按删除前的结构检查叶子，父子一起提交也不能绕过。
        checkMenuIds(menuIds);
        if (menuMapper.exists(new LambdaQueryWrapper<SysMenu>()
                .in(SysMenu::getParentId, menuIds))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先删除子菜单");
        }

        // 2. 只清理角色菜单关联。核对后若有菜单被删除，回滚本批删除和关联清理。
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>()
                .in(SysRoleMenu::getMenuId, menuIds));
        if (menuMapper.deleteByIds(menuIds) != menuIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单不存在");
        }
    }

    /**
     * 批量写入前核对整批目标。
     *
     * @param menuIds 菜单 ID 列表
     */
    private void checkMenuIds(List<Long> menuIds) {
        if (menuIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                .in(SysMenu::getMenuId, menuIds)) != menuIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单不存在");
        }
    }

    /**
     * 校验菜单资料、权限引用及调整后的父子关系。
     *
     * @param menuId 编辑的菜单 ID，新增时为空
     * @param menuUpdateDTO 菜单资料
     */
    private void checkMenu(Long menuId, MenuUpdateDTO menuUpdateDTO) {
        // 1. 先检查表单，指定了权限时还要确认字典项存在。
        menuValidator.checkFields(menuUpdateDTO);
        if (menuUpdateDTO.getPermissionId() != null
                && !permissionMapper.exists(new LambdaQueryWrapper<SysPermission>()
                        .eq(SysPermission::getPermissionId, menuUpdateDTO.getPermissionId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "关联权限不存在");
        }

        // 2. 根据当前父链检查移动后是否成环。
        Map<Long, SysMenu> menus = menuMapper.selectMenuStructure();
        if (menuId != null && !menus.containsKey(menuId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单不存在");
        }

        menuValidator.checkStructure(menuId, menuUpdateDTO, menus);
    }

    /**
     * 组装保存结果，不返回树节点的权限码和子节点。
     *
     * @param menu 菜单实体
     * @return 菜单资料
     */
    private MenuVO toMenu(SysMenu menu) {
        return MenuVO.builder()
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
    }
}
