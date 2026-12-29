package com.xuan.service.system.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.RoleCreateDTO;
import com.xuan.dto.RolePatchDTO;
import com.xuan.dto.RoleQueryDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.entity.system.SysPermission;
import com.xuan.entity.system.SysRole;
import com.xuan.entity.system.SysRoleMenu;
import com.xuan.entity.system.SysRolePermission;
import com.xuan.entity.system.SysUserRole;
import com.xuan.mapper.system.MenuMapper;
import com.xuan.mapper.system.PermissionMapper;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.mapper.system.RoleMenuMapper;
import com.xuan.mapper.system.RolePermissionMapper;
import com.xuan.mapper.system.UserRoleMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.system.IRoleService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.system.RoleSummaryVO;
import com.xuan.vo.system.RoleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色与授权服务实现类。
 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements IRoleService {

    private final RoleMapper roleMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final UserRoleMapper userRoleMapper;
    private final PermissionMapper permissionMapper;
    private final MenuMapper menuMapper;
    private final SaTokenAuthorization saTokenAuthorization;

    @Value("${app.registration-role-code}")
    private String registrationRoleCode;

    @Override
    public List<RoleSummaryVO> listRoles(RoleQueryDTO roleQueryDTO) {
        // 1. 列表只查角色资料，打开详情时再查具体权限和菜单。
        String keyword = LikeUtil.escape(roleQueryDTO.getKeyword());
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(roleQueryDTO.getStatus() != null, SysRole::getStatus, roleQueryDTO.getStatus())
                .and(keyword != null, query -> query
                        .like(SysRole::getRoleCode, keyword)
                        .or()
                        .like(SysRole::getRoleName, keyword))
                .orderByAsc(SysRole::getRoleId));

        // 2. 按查询顺序返回角色摘要。
        return BeanUtil.copyToList(roles, RoleSummaryVO.class);
    }

    @Override
    @Transactional(readOnly = true)
    public RoleVO getRoleById(Long roleId) {
        // 1. 先确认角色仍存在，再按角色 ID 查询授权。
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "角色不存在");
        }
        RoleVO result = BeanUtil.copyProperties(role, RoleVO.class);

        // 2. 回显已分配的权限和菜单，停用项也要保留。
        result.setPermissionIds(listPermissionIds(roleId));
        result.setMenuIds(listMenuIds(roleId));
        return result;
    }

    /**
     * 读取角色保存的权限，停用的权限也需要在详情中显示。
     *
     * @param roleId 角色 ID
     * @return 升序排列的权限 ID，便于与提交的列表逐项比较
     */
    private List<Long> listPermissionIds(Long roleId) {
        return rolePermissionMapper.selectObjs(new LambdaQueryWrapper<SysRolePermission>()
                .select(SysRolePermission::getPermissionId)
                .eq(SysRolePermission::getRoleId, roleId)
                .orderByAsc(SysRolePermission::getPermissionId));
    }

    /**
     * 按角色读取已分配的菜单，菜单是否停用不影响这里的结果。
     *
     * @param roleId 角色 ID
     * @return 升序排列的菜单 ID
     */
    private List<Long> listMenuIds(Long roleId) {
        return roleMenuMapper.selectObjs(new LambdaQueryWrapper<SysRoleMenu>()
                .select(SysRoleMenu::getMenuId)
                .eq(SysRoleMenu::getRoleId, roleId)
                .orderByAsc(SysRoleMenu::getMenuId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Long selectRegistrationRole() {
        // 1. 没有配置就不选角色，即使库里有 member 也不自动使用。
        if (registrationRoleCode.isBlank()) {
            return null;
        }

        // 2. 每次按角色码重查，菜单和已停用的权限也要检查。
        return roleMapper.selectRegistrationRole(registrationRoleCode, SecurityConst.REGISTRATION_PERMISSIONS);
    }

    @Override
    @Transactional
    public RoleVO addRole(RoleCreateDTO roleCreateDTO) {
        // 1. 先保存角色资料，不自动授予权限。
        SysRole role = BeanUtil.copyProperties(roleCreateDTO, SysRole.class);
        roleMapper.insert(role);

        // 2. 保存后检查管理员是否仍可用。新角色默认没有权限和菜单。
        saTokenAuthorization.checkLastAdmin();
        RoleVO result = BeanUtil.copyProperties(role, RoleVO.class);
        result.setPermissionIds(List.of());
        result.setMenuIds(List.of());
        return result;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RoleVO updateRole(Long roleId, RolePatchDTO rolePatchDTO) {
        // 1. 按提交的字段检查权限，哪怕提交的值和原来一样。
        checkRolePatch(rolePatchDTO);

        // 2. 读取原来的状态和范围，判断这次修改是否影响登录。
        List<Long> roleIds = List.of(roleId);
        SysRole originalRole = requireRoles(roleIds).getFirst();

        // 3. 只改资料就保留原授权，只改授权也不覆盖角色资料。
        boolean grantsChanged = rolePatchDTO.hasGrants() && replaceGrants(roleId, rolePatchDTO);
        if (rolePatchDTO.hasProfile()) {
            roleMapper.update(new SysRole(), new LambdaUpdateWrapper<SysRole>()
                    .eq(SysRole::getRoleId, roleId)
                    .set(rolePatchDTO.getRoleName() != null, SysRole::getRoleName, rolePatchDTO.getRoleName())
                    .set(rolePatchDTO.hasDescription(), SysRole::getDescription, rolePatchDTO.getDescription())
                    .set(rolePatchDTO.getDataScope() != null, SysRole::getDataScope, rolePatchDTO.getDataScope())
                    .set(rolePatchDTO.getStatus() != null, SysRole::getStatus, rolePatchDTO.getStatus()));
        }

        // 4. 启停角色会影响登录。停用期间只改范围或授权，等重新启用时再生效。
        boolean statusChanged = rolePatchDTO.getStatus() != null
                && !rolePatchDTO.getStatus().equals(originalRole.getStatus());
        boolean scopeChanged = rolePatchDTO.getDataScope() != null
                && !rolePatchDTO.getDataScope().equals(originalRole.getDataScope());
        if (statusChanged || (originalRole.getStatus() == 1 && (scopeChanged || grantsChanged))) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listUserIdsByRoleIds(roleIds));
        }

        // 5. 最后一起检查范围、状态和授权。若没有管理员了，整次修改都会回滚。
        saTokenAuthorization.checkLastAdmin();
        return getRoleById(roleId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateRoleStatus(List<Long> roleIds, Integer status) {
        // 1. 先确认所有角色都存在，再挑出状态确实要变的角色。
        List<Long> changedRoleIds = requireRoles(roleIds).stream()
                .filter(role -> !status.equals(role.getStatus()))
                .map(SysRole::getRoleId)
                .toList();

        // 2. 启停只改状态，原有权限和菜单留着。只有受影响的账号需要重新登录。
        if (!changedRoleIds.isEmpty()) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listUserIdsByRoleIds(changedRoleIds));
            int updated = roleMapper.update(new SysRole(), new LambdaUpdateWrapper<SysRole>()
                    .in(SysRole::getRoleId, changedRoleIds)
                    .set(SysRole::getStatus, status));
            // 跳过原本就符合的记录时，也要确认整批目标仍然存在。
            if (updated < roleIds.size()) {
                requireRoles(roleIds);
            }
        }

        // 3. 一次停用多个角色时，要看这些角色都停用后还有没有管理员。
        saTokenAuthorization.checkLastAdmin();
    }

    @Override
    @Transactional
    public void batchDeleteRoles(List<Long> roleIds) {
        // 1. 先核齐整批角色。初始角色和后来创建的角色用同一套删除规则。
        List<SysRole> roles = requireRoles(roleIds);

        // 2. 先记下受影响的账号，删掉角色关联后就查不到了。
        List<Long> enabledRoleIds = roles.stream()
                .filter(role -> role.getStatus() == 1)
                .map(SysRole::getRoleId)
                .toList();
        if (!enabledRoleIds.isEmpty()) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listUserIdsByRoleIds(enabledRoleIds));
        }

        // 3. 只删除角色和关联，保留账号、权限和菜单。核对后若有角色被删除，整批回滚。
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getRoleId, roleIds));
        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .in(SysRolePermission::getRoleId, roleIds));
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>()
                .in(SysRoleMenu::getRoleId, roleIds));
        if (roleMapper.deleteByIds(roleIds) != roleIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "角色不存在");
        }

        // 4. 如果删掉了最后一份完整管理权限，角色和关联一起恢复。
        saTokenAuthorization.checkLastAdmin();
    }

    /**
     * 核对部分更新的字段组合及对应操作权限。
     *
     * @param rolePatchDTO 本次提交的资料和授权
     */
    private void checkRolePatch(RolePatchDTO rolePatchDTO) {
        // 1. 资料和授权至少要改一项。改授权时，权限和菜单两个列表必须一起传。
        if (!rolePatchDTO.hasProfile() && !rolePatchDTO.hasGrants()) {
            throw new IllegalArgumentException("请至少提交一项角色资料或授权");
        }
        if ((rolePatchDTO.getPermissionIds() == null) != (rolePatchDTO.getMenuIds() == null)) {
            throw new IllegalArgumentException("权限和菜单必须一起提交");
        }

        // 2. 改资料检查 update，改授权检查 grant。两类一起改就要同时具备两项权限。
        if (rolePatchDTO.hasProfile() && rolePatchDTO.hasGrants()) {
            saTokenAuthorization.dataScope("sys:role:update", "sys:role:grant");
        } else {
            saTokenAuthorization.dataScope(rolePatchDTO.hasProfile() ? "sys:role:update" : "sys:role:grant");
        }
    }

    /**
     * 核对所选角色，任一目标不存在则整批拒绝。
     *
     * @param roleIds 所选角色 ID 列表
     * @return 查到的角色
     */
    private List<SysRole> requireRoles(List<Long> roleIds) {
        IdUtil.requireIds(roleIds);
        List<SysRole> roles = roleMapper.selectByIds(roleIds);
        if (roles.size() != roleIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "角色不存在");
        }
        return roles;
    }

    /**
     * 检查并保存角色的权限和菜单，返回授权是否发生变化。
     *
     * @param roleId 角色 ID
     * @param rolePatchDTO 包含两组完整授权的请求
     * @return 权限或菜单关联是否改变
     */
    private boolean replaceGrants(Long roleId, RolePatchDTO rolePatchDTO) {
        // 1. 核对所选权限是否存在且已启用。
        List<Long> permissionIds = rolePatchDTO.getPermissionIds().stream().sorted().toList();
        if (!permissionIds.isEmpty()) {
            List<SysPermission> permissions = permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                    .select(SysPermission::getPermissionId, SysPermission::getStatus)
                    .in(SysPermission::getPermissionId, permissionIds));
            if (permissions.size() != permissionIds.size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
            }
            if (permissions.stream().anyMatch(permission -> permission.getStatus() != 1)) {
                throw new IllegalArgumentException("不能授予停用的权限");
            }
        }

        // 2. 自动补齐上级菜单，但不会替角色加上缺少的操作权限。
        List<Long> menuIds = completeMenus(rolePatchDTO.getMenuIds(), Set.copyOf(permissionIds));

        // 3. 按 ID 排好再比较，用户只调整了勾选顺序时，无需重写或重新登录。
        boolean permissionsChanged = !permissionIds.equals(listPermissionIds(roleId));
        boolean menusChanged = !menuIds.equals(listMenuIds(roleId));

        // 4. 哪一组变了就替换哪一组。传空数组表示清空这一组。
        if (permissionsChanged) {
            rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                    .eq(SysRolePermission::getRoleId, roleId));
            if (!permissionIds.isEmpty()) {
                rolePermissionMapper.insertRolePermissions(roleId, permissionIds);
            }
        }
        if (menusChanged) {
            roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>()
                    .eq(SysRoleMenu::getRoleId, roleId));
            if (!menuIds.isEmpty()) {
                roleMenuMapper.insertRoleMenus(roleId, menuIds);
            }
        }
        return permissionsChanged || menusChanged;
    }

    /**
     * 补齐选中菜单的所有上级，逐层检查菜单类型和权限。
     *
     * @param selectedMenuIds 选中的菜单 ID 列表
     * @param permissionIds 本次显式授予的启用权限 ID 集合
     * @return 按 ID 升序排列的完整菜单集合
     */
    private List<Long> completeMenus(List<Long> selectedMenuIds, Set<Long> permissionIds) {
        if (selectedMenuIds.isEmpty()) {
            return List.of();
        }

        // 1. 一次读出菜单结构，沿父链检查上级菜单。
        Map<Long, SysMenu> menus = menuMapper.selectMenuStructure();
        Set<Long> completeMenuIds = new HashSet<>();
        for (Long menuId : selectedMenuIds) {
            // 2. 从选中的菜单往上找，同一条路径遇到重复 ID 就说明有循环。
            Set<Long> menuPathIds = new HashSet<>();
            Long currentMenuId = menuId;
            while (currentMenuId != null && !completeMenuIds.contains(currentMenuId)) {
                SysMenu menu = menus.get(currentMenuId);
                if (menu == null) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "菜单或父菜单不存在");
                }
                if (!menuPathIds.add(currentMenuId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "菜单不能形成循环");
                }
                if (menu.getStatus() != 1) {
                    throw new IllegalArgumentException("菜单及其祖先必须全部启用");
                }
                checkMenu(menu, menus.get(menu.getParentId()), permissionIds);
                currentMenuId = menu.getParentId();
            }

            // 3. 整条路径检查通过后才加入结果。多个按钮共用的上级页面只算一次。
            completeMenuIds.addAll(menuPathIds);
            if (completeMenuIds.size() > RolePatchDTO.MAX_GRANTS) {
                throw new IllegalArgumentException("包含祖先节点的菜单不能超过 1000 项");
            }
        }
        return completeMenuIds.stream().sorted().toList();
    }

    /**
     * 按维护树的父子规则核对节点，按钮的上级页面也必须具有独立授权。
     *
     * @param menu 当前节点
     * @param parent 当前节点的父菜单，根级为空
     * @param permissionIds 本次授予的权限 ID 集合
     */
    private void checkMenu(SysMenu menu, SysMenu parent, Set<Long> permissionIds) {
        // 1. 指定了上级却找不到对应菜单时，不能把当前节点当成根节点。
        if (menu.getParentId() != null && parent == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "父菜单不存在");
        }

        // 2. 目录和页面可以放在最外层或目录下，按钮只能挂在页面下。
        boolean validParent = parent == null
                ? "D".equals(menu.getMenuType()) || "M".equals(menu.getMenuType())
                : SysMenu.canContain(parent.getMenuType(), menu.getMenuType());
        if (!validParent) {
            throw new IllegalArgumentException("父菜单类型不匹配");
        }

        // 3. 目录只做分组。页面和按钮各自需要的权限，都要在本次授权中明确选中。
        if ("D".equals(menu.getMenuType())) {
            if (menu.getPermissionId() != null) {
                throw new IllegalArgumentException("目录不能绑定权限");
            }
        } else if (menu.getPermissionId() == null || !permissionIds.contains(menu.getPermissionId())) {
            throw new IllegalArgumentException("请同时授予页面和按钮所需的权限");
        }
    }
}
