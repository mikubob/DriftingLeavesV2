package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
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
import xyz.xuan.pojo.enums.StatusEnum;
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

    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final MenuMapper menuMapper;
    private final PermissionMapper permissionMapper;
    private final RoleMenuService roleMenuService;
    private final RolePermissionService rolePermissionService;

    /**
     * 查询指定用户已启用的角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表，账号停用时返回空列表
     */
    @Override
    public List<String> getRoleKeysByUserId(Long userId) {
        return roleMapper.selectRoleKeysByUserId(userId);
    }

    /**
     * 按角色名称、标识和启停状态分页查询
     *
     * @param roleQueryDTO 分页和筛选条件
     * @return 角色分页结果，按显示顺序和 ID 升序排列
     */
    @Override
    public PageResult<RoleVO> getRolePage(RoleQueryDTO roleQueryDTO) {
        String keyword = roleQueryDTO.getLikeKeyword();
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
     * 查询角色及其直接授权的菜单和权限，包含停用项
     *
     * @param roleId 角色 ID
     * @return 角色详情
     * @throws BusinessException 角色不存在
     */
    @Override
    public RoleDetailVO getRoleDetail(Long roleId) {
        Role role = getById(roleId);
        if (role == null) {
            throw new BusinessException(404, MessageConstants.ROLE_NOT_FOUND);
        }

        RoleDetailVO detail = BeanUtil.copyProperties(role, RoleDetailVO.class);
        detail.setMenuIds(getRoleMenuIds(roleId));
        detail.setPermissionIds(getRolePermissionIds(roleId));
        return detail;
    }

    /**
     * 按菜单 ID 升序查询角色直接授权的菜单
     *
     * @param roleId 角色 ID
     * @return 菜单 ID 列表
     */
    private List<Long> getRoleMenuIds(Long roleId) {
        return roleMenuService.lambdaQuery()
                .select(RoleMenu::getMenuId)
                .eq(RoleMenu::getRoleId, roleId)
                .orderByAsc(RoleMenu::getMenuId)
                .list()
                .stream()
                .map(RoleMenu::getMenuId)
                .toList();
    }

    /**
     * 按权限 ID 升序查询角色的动作权限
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
     * 创建默认启用且无初始授权的角色
     *
     * @param roleDTO 角色资料
     * @return 新建角色的 ID
     */
    @Override
    public Long addRole(RoleDTO roleDTO) {
        Role role = buildRole(roleDTO);
        role.setStatus(StatusEnum.ENABLED.getCode());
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
            throw new BusinessException(404, MessageConstants.ROLE_NOT_FOUND);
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
     * 更新角色的启停状态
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
            throw new BusinessException(404, MessageConstants.ROLE_NOT_FOUND);
        }
    }

    /**
     * 批量删除角色并清理用户、菜单和权限关联
     *
     * @param roleIds 角色 ID 列表
     */
    @Override
    @Transactional
    public void deleteRoles(List<Long> roleIds) {
        List<Long> existingIds = lambdaQuery()
                .select(Role::getId)
                .in(Role::getId, roleIds)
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
     * 校验完整菜单层级，仅新增或移除有变化的菜单授权
     *
     * @param roleId  角色 ID
     * @param menuIds 最终保留的菜单 ID 列表
     * @throws BusinessException 角色或菜单不存在，或缺少父目录
     */
    @Override
    @Transactional
    public void setRoleMenus(Long roleId, List<Long> menuIds) {
        checkRoleExists(roleId);
        Set<Long> selectedIds = new LinkedHashSet<>(menuIds);
        if (!selectedIds.isEmpty()) {
            checkSelectedMenus(selectedIds);
        }

        Set<Long> currentIds = new LinkedHashSet<>(getRoleMenuIds(roleId));
        List<Long> addedIds = CollUtil.subtractToList(selectedIds, currentIds);
        List<Long> removedIds = CollUtil.subtractToList(currentIds, selectedIds);

        if (!addedIds.isEmpty()) {
            List<RoleMenu> grants = addedIds.stream()
                    .map(menuId -> RoleMenu.builder()
                            .roleId(roleId)
                            .menuId(menuId)
                            .build())
                    .toList();
            roleMenuService.saveBatch(grants);
        }
        if (!removedIds.isEmpty()) {
            roleMenuService.lambdaUpdate()
                    .eq(RoleMenu::getRoleId, roleId)
                    .in(RoleMenu::getMenuId, removedIds)
                    .remove();
        }
    }

    /**
     * 校验菜单是否存在及其父目录是否选中
     *
     * @param selectedIds 去重后的菜单 ID
     * @throws BusinessException 菜单不存在或未选择父目录
     */
    private void checkSelectedMenus(Set<Long> selectedIds) {
        LambdaQueryWrapper<Menu> menuQuery = Wrappers.<Menu>lambdaQuery()
                .select(Menu::getId, Menu::getParentId)
                .in(Menu::getId, selectedIds);
        List<Menu> menus = menuMapper.selectList(menuQuery);
        if (menus.size() != selectedIds.size()) {
            throw new BusinessException(404, MessageConstants.MENU_NOT_FOUND);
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
     * 更新角色的动作权限，授予和撤销分别鉴权
     *
     * @param roleId        角色 ID
     * @param permissionIds 最终保留的权限 ID 列表
     * @throws BusinessException 角色或新增的权限不存在
     */
    @Override
    @Transactional
    public void setRolePermissions(Long roleId, List<Long> permissionIds) {
        checkRoleExists(roleId);
        Set<Long> currentIds = new LinkedHashSet<>(getRolePermissionIds(roleId));
        Set<Long> selectedIds = new LinkedHashSet<>(permissionIds);
        List<Long> addedIds = CollUtil.subtractToList(selectedIds, currentIds);
        List<Long> removedIds = CollUtil.subtractToList(currentIds, selectedIds);

        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        if (!addedIds.isEmpty()) {
            admin.checkPermission(AuthConstants.ROLE_PERMISSION_ADD);
        }
        if (!removedIds.isEmpty()) {
            admin.checkPermission(AuthConstants.ROLE_PERMISSION_DELETE);
        }

        if (!addedIds.isEmpty()) {
            LambdaQueryWrapper<Permission> permissionQuery = Wrappers.<Permission>lambdaQuery()
                    .select(Permission::getId)
                    .in(Permission::getId, addedIds);
            List<Permission> permissions = permissionMapper.selectList(permissionQuery);
            if (permissions.size() != addedIds.size()) {
                throw new BusinessException(404, MessageConstants.PERMISSION_NOT_FOUND);
            }
            List<RolePermission> grants = addedIds.stream()
                    .map(permissionId -> RolePermission.builder()
                            .roleId(roleId)
                            .permissionId(permissionId)
                            .build())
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
     * 校验待授权的角色是否存在
     *
     * @param roleId 角色 ID
     * @throws BusinessException 角色不存在
     */
    private void checkRoleExists(Long roleId) {
        boolean roleExists = lambdaQuery()
                .eq(Role::getId, roleId)
                .exists();
        if (!roleExists) {
            throw new BusinessException(404, MessageConstants.ROLE_NOT_FOUND);
        }
    }
}
