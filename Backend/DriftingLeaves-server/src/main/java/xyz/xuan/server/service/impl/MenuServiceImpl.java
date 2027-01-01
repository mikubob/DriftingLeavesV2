package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.MenuDTO;
import xyz.xuan.pojo.dto.admin.MenuQueryDTO;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.entity.Permission;
import xyz.xuan.pojo.entity.RoleMenu;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;
import xyz.xuan.pojo.vo.admin.MenuVO;
import xyz.xuan.server.mapper.MenuMapper;
import xyz.xuan.server.mapper.PermissionMapper;
import xyz.xuan.server.mapper.RoleMenuMapper;
import xyz.xuan.server.service.MenuService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台菜单服务实现
 */
@Service("menuService")
@RequiredArgsConstructor
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu> implements MenuService {

    private final MenuMapper menuMapper;
    private final PermissionMapper permissionMapper;
    private final RoleMenuMapper roleMenuMapper;

    /**
     * 查询用户可访问的路由，包含隐藏菜单
     *
     * @param userId 用户 ID
     * @return 可访问的路由树
     */
    @Override
    public List<MenuRouteVO> getRouteTreeByUserId(Long userId) {
        List<Menu> authorizedMenus = menuMapper.selectAuthorizedMenusByUserId(userId);
        return buildMenuTree(authorizedMenus);
    }

    /**
     * 查询管理菜单树，保留匹配菜单的上级目录
     *
     * @param menuQueryDTO 菜单筛选条件
     * @return 管理菜单树
     */
    @Override
    public List<MenuRouteVO> getMenuTree(MenuQueryDTO menuQueryDTO) {
        List<Menu> menus = lambdaQuery()
                .orderByAsc(Menu::getOrderNum, Menu::getId)
                .list();
        List<MenuRouteVO> menuTree = buildMenuTree(menus);
        if (menuQueryDTO.hasFilters()) {
            filterMenuTree(menuTree, menuQueryDTO);
        }
        return menuTree;
    }

    /**
     * 按父子关系构建菜单树，忽略缺少父节点的分支
     *
     * @param menus 已排序的菜单列表
     * @return 菜单树
     */
    private List<MenuRouteVO> buildMenuTree(List<Menu> menus) {
        List<MenuRouteVO> routes = BeanUtil.copyToList(menus, MenuRouteVO.class);
        Map<Long, MenuRouteVO> routeById = new HashMap<>();
        for (MenuRouteVO route : routes) {
            routeById.put(route.getId(), route);
        }

        List<MenuRouteVO> rootRoutes = new ArrayList<>();
        for (MenuRouteVO route : routes) {
            if (route.getParentId() == null) {
                rootRoutes.add(route);
                continue;
            }
            MenuRouteVO parentRoute = routeById.get(route.getParentId());
            if (parentRoute != null) {
                parentRoute.getChildren().add(route);
            }
        }
        return rootRoutes;
    }

    /**
     * 仅保留匹配筛选条件的菜单及其上级目录
     *
     * @param menus        当前层菜单
     * @param menuQueryDTO 菜单筛选条件
     */
    private void filterMenuTree(List<MenuRouteVO> menus, MenuQueryDTO menuQueryDTO) {
        String keyword = menuQueryDTO.getKeyword();
        Integer isDisable = menuQueryDTO.getIsDisable();
        menus.removeIf(menu -> {
            List<MenuRouteVO> children = menu.getChildren();
            filterMenuTree(children, menuQueryDTO);
            if (!children.isEmpty()) {
                return false;
            }
            if (isDisable != null && !isDisable.equals(menu.getIsDisable())) {
                return true;
            }
            if (StrUtil.isEmpty(keyword)) {
                return false;
            }
            if (StrUtil.containsIgnoreCase(menu.getTitle(), keyword)) {
                return false;
            }
            return !StrUtil.containsIgnoreCase(menu.getName(), keyword);
        });
    }

    /**
     * 查询菜单资料和当前状态
     *
     * @param menuId 菜单 ID
     * @return 不含子节点的菜单详情
     * @throws BusinessException 菜单不存在
     */
    @Override
    public MenuVO getMenuDetail(Long menuId) {
        Menu menu = getById(menuId);
        if (menu == null) {
            throw new BusinessException(404, MessageConstants.MENU_NOT_FOUND);
        }
        return BeanUtil.copyProperties(menu, MenuVO.class);
    }

    /**
     * 新增菜单，默认启用
     *
     * @param menuDTO 菜单资料
     * @return 新增菜单的 ID
     * @throws BusinessException 父菜单不存在
     */
    @Override
    public Long addMenu(MenuDTO menuDTO) {
        Menu menu = buildMenu(menuDTO);
        menu.setIsDisable(YesNoEnum.NO.getCode());
        save(menu);
        return menu.getId();
    }

    /**
     * 校验菜单层级并更新菜单资料
     *
     * @param menuId  菜单 ID
     * @param menuDTO 菜单资料
     * @throws BusinessException 菜单或父菜单不存在，或调整层级会形成循环
     */
    @Override
    public void updateMenu(Long menuId, MenuDTO menuDTO) {
        Menu currentMenu = getById(menuId);
        if (currentMenu == null) {
            throw new BusinessException(404, MessageConstants.MENU_NOT_FOUND);
        }
        Menu menu = buildMenu(menuDTO);
        Long parentId = menu.getParentId();
        if (parentId != null && !parentId.equals(currentMenu.getParentId())) {
            List<Menu> menus = lambdaQuery()
                    .select(Menu::getId, Menu::getParentId)
                    .list();
            Map<Long, Long> parentIdByMenuId = new HashMap<>();
            for (Menu candidateMenu : menus) {
                parentIdByMenuId.put(candidateMenu.getId(), candidateMenu.getParentId());
            }
            while (parentId != null) {
                if (parentId.equals(menuId)) {
                    throw new BusinessException(400, "父菜单不能是自身或下级菜单");
                }
                parentId = parentIdByMenuId.get(parentId);
            }
        }
        menu.setId(menuId);
        boolean updated = updateById(menu);
        if (!updated) {
            throw new BusinessException(404, MessageConstants.MENU_NOT_FOUND);
        }
    }

    /**
     * 提取可编辑字段并检查父菜单关联
     *
     * @param menuDTO 菜单资料
     * @return 待保存的菜单
     * @throws BusinessException 父菜单不存在
     */
    private Menu buildMenu(MenuDTO menuDTO) {
        Menu menu = BeanUtil.copyProperties(menuDTO, Menu.class);
        menu.setTitle(menu.getTitle().strip());
        menu.setPath(menu.getPath().strip());
        Long parentId = menu.getParentId();
        if (parentId == null) {
            return menu;
        }
        Menu parentMenu = menuMapper.selectById(parentId);
        if (parentMenu == null) {
            throw new BusinessException(404, "父菜单不存在");
        }
        return menu;
    }

    /**
     * 设置菜单启停状态，子菜单状态和角色授权保持不变
     *
     * @param menuId    菜单 ID
     * @param isDisable 0 启用，1 禁用
     * @throws BusinessException 菜单不存在
     */
    @Override
    public void updateMenuStatus(Long menuId, Integer isDisable) {
        boolean updated = lambdaUpdate()
                .eq(Menu::getId, menuId)
                .set(Menu::getIsDisable, isDisable)
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.MENU_NOT_FOUND);
        }
    }

    /**
     * 删除菜单及其角色授权，忽略不存在的菜单
     *
     * @param menuId 菜单 ID
     * @throws BusinessException 仍有子菜单或权限引用该菜单
     */
    @Override
    @Transactional
    public void deleteMenu(Long menuId) {
        boolean menuExists = lambdaQuery()
                .eq(Menu::getId, menuId)
                .exists();
        if (!menuExists) {
            return;
        }

        boolean hasChildMenus = lambdaQuery()
                .eq(Menu::getParentId, menuId)
                .exists();
        if (hasChildMenus) {
            throw new BusinessException(409, "请先移走子菜单");
        }

        LambdaQueryWrapper<Permission> permissionQuery = Wrappers.<Permission>lambdaQuery()
                .eq(Permission::getMenuId, menuId);
        boolean hasPermissions = permissionMapper.exists(permissionQuery);
        if (hasPermissions) {
            throw new BusinessException(409, "请先移走所属权限");
        }

        LambdaQueryWrapper<RoleMenu> roleMenuQuery = Wrappers.<RoleMenu>lambdaQuery()
                .eq(RoleMenu::getMenuId, menuId);
        roleMenuMapper.delete(roleMenuQuery);
        removeById(menuId);
    }
}
