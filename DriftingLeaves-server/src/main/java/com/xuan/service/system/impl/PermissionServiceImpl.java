package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.dto.system.PermissionCreateDTO;
import com.xuan.dto.system.PermissionQueryDTO;
import com.xuan.dto.system.PermissionUpdateDTO;
import com.xuan.entity.SysPermission;
import com.xuan.mapper.MenuMapper;
import com.xuan.mapper.PermissionMapper;
import com.xuan.mapper.RoleMapper;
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

import java.time.Clock;
import java.util.List;

/**
 * 权限字典服务实现类。
 */
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements IPermissionService {

    private final PermissionMapper permissionMapper;
    private final MenuMapper menuMapper;
    private final RoleMapper roleMapper;
    private final AdminGuard adminGuard;
    private final SaTokenGrantCache grantCache;
    private final Clock clock;

    /**
     * 查询后台权限字典。
     *
     * @param queryDTO 权限筛选参数
     * @return 按 ID 升序排列的权限列表
     */
    @Override
    public List<PermissionVO> list(PermissionQueryDTO queryDTO) {
        // 权限码和名称按字面包含匹配，其他条件对两者同时生效。
        String keyword = LikeUtils.escape(queryDTO.getKeyword());
        Long id = queryDTO.getId() == null ? null : Long.valueOf(queryDTO.getId());
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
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
    public PermissionVO create(PermissionCreateDTO createDTO) {
        Long roleId = adminGuard.lockAdminRole();
        // 只写字典，权限码唯一性由数据库约束保证。
        SysPermission permission = SysPermission.builder()
                .permissionCode(createDTO.getPermissionCode())
                .permissionName(createDTO.getPermissionName())
                .module(createDTO.getModule())
                .description(createDTO.getDescription())
                .status(createDTO.getStatus())
                .build();
        permissionMapper.insert(permission);
        adminGuard.checkLastAdmin(roleId);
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
    public PermissionVO update(Long permissionId, PermissionUpdateDTO updateDTO) {
        // 1. 锁定原记录，只有启停权限才改变账号授权。
        Long roleId = adminGuard.lockAdminRole();
        List<Long> ids = List.of(permissionId);
        SysPermission original = lockPermissions(ids).getFirst();
        if (!original.getStatus().equals(updateDTO.getStatus())) {
            grantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(ids));
        }

        // 2. 权限码不可改，显式设置说明以支持传 null 清空。
        permissionMapper.update(new SysPermission(), new LambdaUpdateWrapper<SysPermission>()
                .eq(SysPermission::getPermissionId, permissionId)
                .set(SysPermission::getPermissionName, updateDTO.getPermissionName())
                .set(SysPermission::getModule, updateDTO.getModule())
                .set(SysPermission::getDescription, updateDTO.getDescription())
                .set(SysPermission::getStatus, updateDTO.getStatus()));
        adminGuard.checkLastAdmin(roleId);
        return toPermission(permissionMapper.selectById(permissionId));
    }

    /**
     * 批量启停权限。
     *
     * @param ids 权限 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional
    public void changeStatus(List<Long> ids, Integer status) {
        // 1. 核对整批目标，排除状态未变化的权限。
        Long roleId = adminGuard.lockAdminRole();
        List<Long> changed = lockPermissions(ids).stream()
                .filter(permission -> !status.equals(permission.getStatus()))
                .map(SysPermission::getPermissionId).toList();

        // 2. 保留角色关联，按整批最终状态检查管理员。
        if (!changed.isEmpty()) {
            grantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(changed));
            permissionMapper.update(SysPermission.builder().status(status).build(),
                    new LambdaUpdateWrapper<SysPermission>().in(SysPermission::getPermissionId, changed));
        }
        adminGuard.checkLastAdmin(roleId);
    }

    /**
     * 删除自定义权限及角色关联。
     *
     * @param ids 权限 ID 列表
     */
    @Override
    @Transactional
    public void delete(List<Long> ids) {
        // 1. 预置权限按权限码保护，停用或隐藏的菜单同样不能留下悬空引用。
        Long roleId = adminGuard.lockAdminRole();
        List<SysPermission> permissions = lockPermissions(ids);
        if (permissions.stream().anyMatch(p -> SecurityConst.FIXED_PERMISSIONS.contains(p.getPermissionCode()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "固定权限不可删除");
        }
        if (menuMapper.selectReferenceForUpdate(ids) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "权限仍被菜单引用");
        }

        // 2. 删除已停用的权限不改变有效授权。清理关系前先保存受影响账号。
        List<Long> enabled = permissions.stream().filter(p -> p.getStatus() == 1)
                .map(SysPermission::getPermissionId).toList();
        if (!enabled.isEmpty()) {
            grantCache.revokeAfterCommit(roleMapper.listAffectedUserIds(enabled));
        }
        roleMapper.deletePermissionRelations(ids);
        permissionMapper.deleteByIds(ids);
        adminGuard.checkLastAdmin(roleId);
    }

    /**
     * 按主键顺序锁定权限，任一目标不存在则整批拒绝。
     *
     * @param ids 所选权限 ID 列表
     * @return 已锁定的权限
     */
    private List<SysPermission> lockPermissions(List<Long> ids) {
        List<SysPermission> permissions = permissionMapper.selectForUpdate(ids);
        if (permissions.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
        }
        return permissions;
    }

    /**
     * 将数据库时区的维护时间转换为 UTC 时间点。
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
                .createTime(permission.getCreateTime().atZone(clock.getZone()).toInstant())
                .updateTime(permission.getUpdateTime().atZone(clock.getZone()).toInstant())
                .build();
    }
}
