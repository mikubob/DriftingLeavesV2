package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.RoleDTO;
import xyz.xuan.pojo.dto.admin.RoleQueryDTO;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.entity.Permission;
import xyz.xuan.pojo.entity.Role;
import xyz.xuan.pojo.entity.RoleMenu;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.pojo.vo.admin.RoleDetailVO;
import xyz.xuan.pojo.vo.admin.RoleVO;
import xyz.xuan.server.mapper.MenuMapper;
import xyz.xuan.server.mapper.PermissionMapper;
import xyz.xuan.server.mapper.RoleMapper;
import xyz.xuan.server.mapper.UserRoleMapper;
import xyz.xuan.server.service.RoleMenuService;
import xyz.xuan.server.service.RolePermissionService;
import xyz.xuan.server.service.RoleService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 角色服务实现
 */
@Service("roleService")
@RequiredArgsConstructor
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {

    private final UserRoleMapper userRoleMapper;
    private final MenuMapper menuMapper;
    private final PermissionMapper permissionMapper;
    private final RoleMenuService roleMenuService;
    private final RolePermissionService rolePermissionService;

    /**
     * 查询当前账号已启用的角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表，账号停用时返回空列表
     */
    @Override
    public List<String> getRoleKeysByUserId(Long userId) {
        return baseMapper.selectRoleKeysByUserId(userId);
    }

    /**
     * 按角色名称或标识搜索，显示顺序相同时按 ID 排列
     *
     * @param roleQueryDTO 分页和筛选条件
     * @return 角色列表，不加载授权项
     */
    @Override
    public PageResult<RoleVO> getRolePage(RoleQueryDTO roleQueryDTO) {
        String keyword = roleQueryDTO.getKeyword();
        Integer status = roleQueryDTO.getStatus();
        Page<Role> page = new Page<>(roleQueryDTO.getPageNum(), roleQueryDTO.getPageSize());
        lambdaQuery()
                .eq(status != null, Role::getStatus, status)
                .and(StrUtil.isNotEmpty(keyword), condition -> condition
                        .like(Role::getRoleName, keyword)
                        .or()
                        .like(Role::getRoleKey, keyword))
                .orderByAsc(Role::getOrderNum, Role::getId)
                .page(page);
        List<RoleVO> roles = BeanUtil.copyToList(page.getRecords(), RoleVO.class);
        return new PageResult<>(page.getTotal(), roles);
    }

    /**
     * 回显角色直接关联的菜单和权限，停用项也保留勾选
     *
     * @param roleId 角色 ID
     * @return 角色详情
     * @throws BusinessException 角色不存在
     */
    @Override
    public RoleDetailVO getRoleDetail(Long roleId) {
        Role role = getById(roleId);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }

        RoleDetailVO detail = BeanUtil.copyProperties(role, RoleDetailVO.class);
        List<Long> menuIds = roleMenuService.lambdaQuery()
                .select(RoleMenu::getMenuId)
                .eq(RoleMenu::getRoleId, roleId)
                .orderByAsc(RoleMenu::getMenuId)
                .list()
                .stream()
                .map(RoleMenu::getMenuId)
                .toList();
        detail.setMenuIds(menuIds);
        detail.setPermissionIds(getRolePermissionIds(roleId));
        return detail;
    }

    /**
     * 按 ID 顺序读取角色的全部权限关联
     *
     * @param roleId 角色 ID
     * @return 权限 ID 列表
     */
    private List<Long> getRolePermissionIds(Long roleId) {
        return rolePermissionService.lambdaQuery()
                .select(RolePermission::getPermissionId)
                .eq(RolePermission::getRoleId, roleId)
                .orderByAsc(RolePermission::getPermissionId)
                .list()
                .stream()
                .map(RolePermission::getPermissionId)
                .toList();
    }

    /**
     * 新建启用的角色，暂不授予菜单和权限
     *
     * @param roleDTO 角色资料
     * @return 新建角色的 ID
     */
    @Override
    public Long addRole(RoleDTO roleDTO) {
        Role role = buildRole(roleDTO);
        role.setStatus(1);
        save(role);
        return role.getId();
    }

    /**
     * 更新角色资料，允许清空备注
     *
     * @param roleId  角色 ID
     * @param roleDTO 角色资料
     * @throws BusinessException 角色不存在
     */
    @Override
    public void updateRole(Long roleId, RoleDTO roleDTO) {
        Role role = buildRole(roleDTO);
        role.setId(roleId);
        boolean updated = updateById(role);
        if (!updated) {
            throw new BusinessException(404, "角色不存在");
        }
    }

    /**
     * 提取角色资料并去除名称和标识首尾的空白
     *
     * @param roleDTO 角色资料
     * @return 待保存的角色
     */
    private Role buildRole(RoleDTO roleDTO) {
        Role role = BeanUtil.copyProperties(roleDTO, Role.class);
        role.setRoleName(role.getRoleName().strip());
        role.setRoleKey(role.getRoleKey().strip());
        return role;
    }

    /**
     * 只更新角色状态，已有会话下次请求时重新查询有效授权
     *
     * @param roleId 角色 ID
     * @param status 1 启用，0 禁用
     * @throws BusinessException 角色不存在
     */
    @Override
    public void updateRoleStatus(Long roleId, Integer status) {
        boolean updated = lambdaUpdate()
                .eq(Role::getId, roleId)
                .set(Role::getStatus, status)
                .update();
        if (!updated) {
            throw new BusinessException(404, "角色不存在");
        }
    }

    /**
     * 跳过不存在的角色，在同一事务内清理三类关联并删除角色
     *
     * @param roleIds 角色 ID 列表
     */
    @Override
    @Transactional
    public void deleteRoles(List<Long> roleIds) {
        List<Long> existingIds = lambdaQuery()
                .select(Role::getId)
                .in(Role::getId, roleIds)
                .last("FOR UPDATE")
                .list()
                .stream()
                .map(Role::getId)
                .toList();
        if (existingIds.isEmpty()) {
            return;
        }

        userRoleMapper.delete(Wrappers.<UserRole>lambdaQuery().in(UserRole::getRoleId, existingIds));
        roleMenuService.lambdaUpdate()
                .in(RoleMenu::getRoleId, existingIds)
                .remove();
        rolePermissionService.lambdaUpdate()
                .in(RolePermission::getRoleId, existingIds)
                .remove();
        removeByIds(existingIds);
    }

    /**
     * 校验整组选中菜单及父目录后，只替换该角色的菜单
     *
     * @param roleId  角色 ID
     * @param menuIds 最终保留的菜单 ID 列表
     * @throws BusinessException 角色或菜单不存在，或缺少父目录
     */
    @Override
    @Transactional
    public void setRoleMenus(Long roleId, List<Long> menuIds) {
        lockRoleForGrant(roleId);
        Set<Long> selectedIds = new LinkedHashSet<>(menuIds);
        if (!selectedIds.isEmpty()) {
            checkSelectedMenus(selectedIds);
        }

        roleMenuService.lambdaUpdate()
                .eq(RoleMenu::getRoleId, roleId)
                .remove();
        if (selectedIds.isEmpty()) {
            return;
        }
        List<RoleMenu> grants = selectedIds.stream()
                .map(menuId -> RoleMenu.builder().roleId(roleId).menuId(menuId).build())
                .toList();
        roleMenuService.saveBatch(grants);
    }

    /**
     * 批量确认菜单存在，每个子菜单都须在本角色内选中父目录
     *
     * @param selectedIds 去重后的菜单 ID
     * @throws BusinessException 菜单不存在或未选择父目录
     */
    private void checkSelectedMenus(Set<Long> selectedIds) {
        var menuQuery = Wrappers.<Menu>lambdaQuery()
                .select(Menu::getId, Menu::getParentId)
                .in(Menu::getId, selectedIds)
                .last("FOR UPDATE");
        List<Menu> menus = menuMapper.selectList(menuQuery);
        if (menus.size() != selectedIds.size()) {
            throw new BusinessException(404, "菜单不存在");
        }
        for (Menu menu : menus) {
            Long parentId = menu.getParentId();
            if (parentId == null) {
                continue;
            }
            if (!selectedIds.contains(parentId)) {
                throw new BusinessException(400, "请一并选择父目录");
            }
        }
    }

    /**
     * 只增删本角色变化的权限，在写入前分别检查授予和撤销权限
     *
     * @param roleId        角色 ID
     * @param permissionIds 最终保留的权限 ID 列表
     * @throws BusinessException 角色或权限不存在
     */
    @Override
    @Transactional
    public void setRolePermissions(Long roleId, List<Long> permissionIds) {
        lockRoleForGrant(roleId);
        Set<Long> currentIds = new LinkedHashSet<>(getRolePermissionIds(roleId));
        Set<Long> selectedIds = new LinkedHashSet<>(permissionIds);
        Set<Long> addedIds = new LinkedHashSet<>(selectedIds);
        addedIds.removeAll(currentIds);
        Set<Long> removedIds = new LinkedHashSet<>(currentIds);
        removedIds.removeAll(selectedIds);

        StpLogic admin = SaManager.getStpLogic("admin");
        if (!addedIds.isEmpty()) {
            admin.checkPermission("system:permission:role:add");
        }
        if (!removedIds.isEmpty()) {
            admin.checkPermission("system:permission:role:delete");
        }

        if (!addedIds.isEmpty()) {
            var permissionQuery = Wrappers.<Permission>lambdaQuery()
                    .select(Permission::getId)
                    .in(Permission::getId, addedIds)
                    .last("FOR UPDATE");
            List<Permission> permissions = permissionMapper.selectList(permissionQuery);
            if (permissions.size() != addedIds.size()) {
                throw new BusinessException(404, "权限不存在");
            }
            List<RolePermission> grants = addedIds.stream()
                    .map(permissionId -> RolePermission.builder().roleId(roleId).permissionId(permissionId).build())
                    .toList();
            rolePermissionService.saveBatch(grants);
        }
        if (!removedIds.isEmpty()) {
            rolePermissionService.lambdaUpdate()
                    .eq(RolePermission::getRoleId, roleId)
                    .in(RolePermission::getPermissionId, removedIds)
                    .remove();
        }
    }

    /**
     * 让同一角色的授权覆盖与删除按顺序执行，避免清理后又写入关联
     *
     * @param roleId 角色 ID
     * @throws BusinessException 角色不存在
     */
    private void lockRoleForGrant(Long roleId) {
        Role role = lambdaQuery()
                .select(Role::getId)
                .eq(Role::getId, roleId)
                .last("FOR UPDATE")
                .one();
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
    }
}
