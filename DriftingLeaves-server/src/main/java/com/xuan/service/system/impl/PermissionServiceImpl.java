package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.system.PermissionCreateDTO;
import com.xuan.dto.system.PermissionQueryDTO;
import com.xuan.dto.system.PermissionUpdateDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.entity.system.SysPermission;
import com.xuan.entity.system.SysRolePermission;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.MenuMapper;
import com.xuan.mapper.system.PermissionMapper;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.mapper.system.RolePermissionMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.service.system.IPermissionService;
import com.xuan.utils.LikeUtils;
import com.xuan.vo.system.PermissionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

/**
 * 权限字典服务实现类。
 */
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, SysPermission> implements IPermissionService {

    private final RolePermissionMapper rolePermissionMapper;
    private final MenuMapper menuMapper;
    private final RoleMapper roleMapper;
    private final AdminGuard adminGuard;
    private final SaTokenGrantCache saTokenGrantCache;

    /**
     * 查询后台权限字典。
     *
     * @param queryDTO 权限筛选参数
     * @return 按 ID 升序排列的权限列表
     */
    @Override
    public List<PermissionVO> listPermissions(PermissionQueryDTO queryDTO) {
        // 关键字可以匹配权限码或名称，输入的 % 和 _ 当普通字符处理。
        String keyword = LikeUtils.escape(queryDTO.getKeyword());
        Long id = queryDTO.getId() == null ? null : Long.valueOf(queryDTO.getId());
        return list(new LambdaQueryWrapper<SysPermission>()
                        .eq(id != null, SysPermission::getPermissionId, id)
                        .eq(queryDTO.getModule() != null, SysPermission::getModule, queryDTO.getModule())
                        .eq(queryDTO.getStatus() != null, SysPermission::getStatus, queryDTO.getStatus())
                        .and(keyword != null, query -> query.like(SysPermission::getPermissionCode, keyword)
                                .or().like(SysPermission::getPermissionName, keyword))
                        .orderByAsc(SysPermission::getPermissionId))
                .stream().map(this::toPermission).toList();
    }

    /**
     * 新增权限，不自动授权。
     *
     * @param createDTO 新增权限参数
     * @return 新增的权限
     */
    @Override
    @Transactional
    public PermissionVO addPermission(PermissionCreateDTO createDTO) {
        // 1. 先锁定恢复管理所需的权限，和其他授权写入保持相同的加锁顺序。
        Set<String> required = adminGuard.lockRecoveryPermissions();

        // 2. 新增只写入字典，不自动分给任何角色。重复的权限码由数据库拦住。
        SysPermission permission = SysPermission.builder()
                .permissionCode(createDTO.getPermissionCode())
                .permissionName(createDTO.getPermissionName())
                .module(createDTO.getModule())
                .description(createDTO.getDescription())
                .status(createDTO.getStatus())
                .build();
        save(permission);

        // 3. 提交前确认仍有账号能管理系统。
        adminGuard.checkLastAdmin(required);
        return toPermission(permission);
    }

    /**
     * 修改权限资料及状态。
     *
     * @param permissionId 权限 ID
     * @param updateDTO 权限资料
     * @return 修改后的权限
     */
    @Override
    @Transactional
    public PermissionVO updatePermission(Long permissionId, PermissionUpdateDTO updateDTO) {
        // 1. 先锁定再读原状态，避免把别人刚改过的状态当成旧值。
        Set<String> required = adminGuard.lockRecoveryPermissions();
        List<Long> ids = List.of(permissionId);
        SysPermission original = lockPermissions(ids).getFirst();

        // 2. 只改名称或说明不影响登录。启停权限才需要找出相关账号。
        if (!original.getStatus().equals(updateDTO.getStatus())) {
            saTokenGrantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(ids));
        }

        // 3. 权限码要和接口上的注解保持一致，不能改。说明传 null 可以清空。
        baseMapper.update(new SysPermission(), new LambdaUpdateWrapper<SysPermission>()
                .eq(SysPermission::getPermissionId, permissionId)
                .set(SysPermission::getPermissionName, updateDTO.getPermissionName())
                .set(SysPermission::getModule, updateDTO.getModule())
                .set(SysPermission::getDescription, updateDTO.getDescription())
                .set(SysPermission::getStatus, updateDTO.getStatus()));

        // 4. 如果停用了管理必需的权限，资料和状态一起回滚。
        adminGuard.checkLastAdmin(required);
        return toPermission(getById(permissionId));
    }

    /**
     * 批量启停权限。
     *
     * @param ids 权限 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional
    public void batchUpdateStatus(List<Long> ids, Integer status) {
        // 1. 整批权限都要存在，只更新状态发生变化的那部分。
        Set<String> required = adminGuard.lockRecoveryPermissions();
        List<Long> changed = lockPermissions(ids).stream()
                .filter(permission -> !status.equals(permission.getStatus()))
                .map(SysPermission::getPermissionId).toList();

        // 2. 停用时保留角色关联，重新启用后原来的角色还能用。
        if (!changed.isEmpty()) {
            saTokenGrantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(changed));
            baseMapper.update(SysPermission.builder().status(status).build(),
                    new LambdaUpdateWrapper<SysPermission>().in(SysPermission::getPermissionId, changed));
        }

        // 3. 整批改完再检查，确保仍有人能管理系统。
        adminGuard.checkLastAdmin(required);
    }

    /**
     * 删除未受保护的权限及角色关联。
     *
     * @param ids 权限 ID 列表
     */
    @Override
    @Transactional
    public void batchDeletePermissions(List<Long> ids) {
        // 1. 先锁定管理所需的权限，再锁定这次准备删除的权限。
        Set<String> required = adminGuard.lockRecoveryPermissions();
        List<SysPermission> permissions = lockPermissions(ids);

        // 2. 先检查管理必需项，让调用方能区分“失去管理权限”和“普通内置项不可删”。
        if (permissions.stream().anyMatch(p -> required.contains(p.getPermissionCode()))) {
            throw AuthException.lastAdmin();
        }
        if (permissions.stream().anyMatch(p -> SecurityConst.FIXED_PERMISSIONS.contains(p.getPermissionCode()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "受保护权限不可删除");
        }

        // 3. 隐藏或停用的菜单将来可能重新显示，只要还在使用这个权限就不能删。
        SysMenu menu = menuMapper.selectOne(new LambdaQueryWrapper<SysMenu>()
                .select(SysMenu::getMenuId)
                .in(SysMenu::getPermissionId, ids)
                .last("LIMIT 1 FOR UPDATE"));
        if (menu != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "权限仍被菜单引用");
        }

        // 4. 删除关联前记下受影响的账号。已停用的权限不会影响当前登录。
        List<Long> enabled = permissions.stream().filter(p -> p.getStatus() == 1)
                .map(SysPermission::getPermissionId).toList();
        if (!enabled.isEmpty()) {
            saTokenGrantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(enabled));
        }

        // 5. 先清理所有角色的关联，再删字典项，避免留下找不到的权限 ID。
        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .in(SysRolePermission::getPermissionId, ids));
        removeByIds(ids);
        adminGuard.checkLastAdmin(required);
    }

    /**
     * 按主键顺序锁定权限，任一目标不存在则整批拒绝。
     *
     * @param ids 所选权限 ID 列表
     * @return 已锁定的权限
     */
    private List<SysPermission> lockPermissions(List<Long> ids) {
        List<SysPermission> permissions = baseMapper.selectForUpdate(ids);
        if (permissions.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
        }
        return permissions;
    }

    /**
     * 组装权限字典的返回字段。
     *
     * @param permission 权限实体
     * @return 对外返回的权限资料
     */
    private PermissionVO toPermission(SysPermission permission) {
        return PermissionVO.builder()
                .permissionId(permission.getPermissionId())
                .permissionCode(permission.getPermissionCode())
                .permissionName(permission.getPermissionName())
                .module(permission.getModule())
                .description(permission.getDescription())
                .status(permission.getStatus())
                .createTime(permission.getCreateTime())
                .updateTime(permission.getUpdateTime())
                .build();
    }
}
