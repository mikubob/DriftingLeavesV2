package com.xuan.service.system.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.PermissionCreateDTO;
import com.xuan.dto.PermissionQueryDTO;
import com.xuan.dto.PermissionUpdateDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.entity.system.SysPermission;
import com.xuan.entity.system.SysRolePermission;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.MenuMapper;
import com.xuan.mapper.system.PermissionMapper;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.mapper.system.RolePermissionMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.system.IPermissionService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.system.PermissionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 权限字典服务实现类。
 */
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements IPermissionService {

    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final MenuMapper menuMapper;
    private final RoleMapper roleMapper;
    private final SaTokenAuthorization saTokenAuthorization;

    @Override
    public List<PermissionVO> listPermissions(PermissionQueryDTO permissionQueryDTO) {
        // 关键字可以匹配权限码或名称，输入的 % 和 _ 当普通字符处理。
        String keyword = LikeUtil.escape(permissionQueryDTO.getKeyword());
        Long permissionId = permissionQueryDTO.getId();
        String module = permissionQueryDTO.getModule();
        Integer status = permissionQueryDTO.getStatus();
        List<SysPermission> permissions = permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .eq(permissionId != null, SysPermission::getPermissionId, permissionId)
                .eq(module != null, SysPermission::getModule, module)
                .eq(status != null, SysPermission::getStatus, status)
                .and(keyword != null, query -> query
                        .like(SysPermission::getPermissionCode, keyword)
                        .or()
                        .like(SysPermission::getPermissionName, keyword))
                .orderByAsc(SysPermission::getPermissionId));
        return BeanUtil.copyToList(permissions, PermissionVO.class);
    }

    @Override
    @Transactional
    public PermissionVO addPermission(PermissionCreateDTO permissionCreateDTO) {
        // 1. 新增只写入字典，不自动分给任何角色。重复的权限码由数据库拦住。
        SysPermission permission = BeanUtil.copyProperties(permissionCreateDTO, SysPermission.class);
        permissionMapper.insert(permission);

        // 2. 提交前确认仍有账号能管理系统。
        saTokenAuthorization.checkLastAdmin();
        return BeanUtil.copyProperties(permission, PermissionVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PermissionVO updatePermission(Long permissionId, PermissionUpdateDTO permissionUpdateDTO) {
        // 1. 读取原状态，判断是否需要注销会话。
        List<Long> permissionIds = List.of(permissionId);
        SysPermission original = requirePermissions(permissionIds).getFirst();

        // 2. 只改名称或说明不影响登录。启停权限才需要找出相关账号。
        if (!original.getStatus().equals(permissionUpdateDTO.getStatus())) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listAffectedUserIds(permissionIds));
        }

        // 3. 权限码要和接口上的注解保持一致，不能改。说明传 null 可以清空。
        permissionMapper.update(new SysPermission(), new LambdaUpdateWrapper<SysPermission>()
                .eq(SysPermission::getPermissionId, permissionId)
                .set(SysPermission::getPermissionName, permissionUpdateDTO.getPermissionName())
                .set(SysPermission::getModule, permissionUpdateDTO.getModule())
                .set(SysPermission::getDescription, permissionUpdateDTO.getDescription())
                .set(SysPermission::getStatus, permissionUpdateDTO.getStatus()));

        // 4. 原值保存也可能影响零行，回读时一并检查权限是否仍存在。
        SysPermission saved = permissionMapper.selectById(permissionId);
        if (saved == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
        }
        saTokenAuthorization.checkLastAdmin();
        return BeanUtil.copyProperties(saved, PermissionVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdatePermissionStatus(List<Long> permissionIds, Integer status) {
        // 1. 整批权限都要存在，只更新状态发生变化的那部分。
        List<Long> changedPermissionIds = requirePermissions(permissionIds).stream()
                .filter(permission -> !status.equals(permission.getStatus()))
                .map(SysPermission::getPermissionId)
                .toList();

        // 2. 停用时保留角色关联，重新启用后原来的角色还能用。
        if (!changedPermissionIds.isEmpty()) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listAffectedUserIds(changedPermissionIds));
            int updated = permissionMapper.update(new SysPermission(), new LambdaUpdateWrapper<SysPermission>()
                    .in(SysPermission::getPermissionId, changedPermissionIds)
                    .set(SysPermission::getStatus, status));
            // 跳过原本就符合的记录时，也要确认整批目标仍然存在。
            if (updated < permissionIds.size()) {
                requirePermissions(permissionIds);
            }
        }

        // 3. 整批改完再检查，确保仍有人能管理系统。
        saTokenAuthorization.checkLastAdmin();
    }

    @Override
    @Transactional
    public void batchDeletePermissions(List<Long> permissionIds) {
        // 1. 核齐这次准备删除的权限。
        List<SysPermission> permissions = requirePermissions(permissionIds);

        // 2. 先检查管理必需项，让调用方能区分“失去管理权限”和“普通内置项不可删”。
        if (permissions.stream()
                .anyMatch(permission -> SecurityConst.RECOVERY_PERMISSIONS.contains(permission.getPermissionCode()))) {
            throw AuthException.lastAdmin();
        }
        if (permissions.stream()
                .anyMatch(permission -> SecurityConst.FIXED_PERMISSIONS.contains(permission.getPermissionCode()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "受保护权限不可删除");
        }

        // 3. 隐藏或停用的菜单将来可能重新显示，只要还在使用这个权限就不能删。
        if (menuMapper.exists(new LambdaQueryWrapper<SysMenu>()
                .in(SysMenu::getPermissionId, permissionIds))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "权限仍被菜单引用");
        }

        // 4. 删除关联前记下受影响的账号。已停用的权限不会影响当前登录。
        List<Long> enabledPermissionIds = permissions.stream()
                .filter(permission -> permission.getStatus() == 1)
                .map(SysPermission::getPermissionId)
                .toList();
        if (!enabledPermissionIds.isEmpty()) {
            saTokenAuthorization.revokeAfterCommit(roleMapper.listAffectedUserIds(enabledPermissionIds));
        }

        // 5. 先清理角色关联，再删字典项。实际删除数不足时，回滚关联清理并保留会话。
        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>()
                .in(SysRolePermission::getPermissionId, permissionIds));
        if (permissionMapper.deleteByIds(permissionIds) != permissionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
        }
        saTokenAuthorization.checkLastAdmin();
    }

    /**
     * 核对所选权限，任一目标不存在则整批拒绝。
     *
     * @param permissionIds 所选权限 ID 列表
     * @return 查到的权限
     */
    private List<SysPermission> requirePermissions(List<Long> permissionIds) {
        IdUtil.requireIds(permissionIds);
        List<SysPermission> permissions = permissionMapper.selectByIds(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "权限不存在");
        }
        return permissions;
    }
}
