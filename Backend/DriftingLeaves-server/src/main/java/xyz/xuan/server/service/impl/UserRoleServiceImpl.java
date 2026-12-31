package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.entity.Role;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.server.mapper.RoleMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.mapper.UserRoleMapper;
import xyz.xuan.server.service.UserRoleService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户角色关联和授权管理
 */
@Service("userRoleService")
@RequiredArgsConstructor
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    /**
     * 按角色 ID 升序查询关联，不过滤停用角色
     *
     * @param userId 用户 ID
     * @return 已关联的角色 ID 列表
     */
    @Override
    public List<Long> getRoleIdsByUserId(Long userId) {
        return lambdaQuery()
                .select(UserRole::getRoleId)
                .eq(UserRole::getUserId, userId)
                .orderByAsc(UserRole::getRoleId)
                .list()
                .stream()
                .map(UserRole::getRoleId)
                .toList();
    }

    /**
     * 锁定用户，按角色关联的实际变化分别校验分配和撤销权限
     *
     * @param userId  用户 ID
     * @param roleIds 完整的角色 ID 列表
     * @throws BusinessException 用户或角色不存在，或本人将失去后台管理权限
     */
    @Override
    @Transactional
    public void setUserRoles(Long userId, List<Long> roleIds) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .select(User::getId)
                .eq(User::getId, userId)
                .last("FOR UPDATE"));
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }

        Set<Long> currentIds = new LinkedHashSet<>(getRoleIdsByUserId(userId));
        Set<Long> selectedIds = new LinkedHashSet<>(roleIds);
        Set<Long> addedIds = new LinkedHashSet<>(selectedIds);
        addedIds.removeAll(currentIds);
        Set<Long> removedIds = new LinkedHashSet<>(currentIds);
        removedIds.removeAll(selectedIds);

        StpLogic admin = SaManager.getStpLogic("admin");
        if (!addedIds.isEmpty()) {
            admin.checkPermission("system:user:role:add");
        }
        if (!removedIds.isEmpty()) {
            admin.checkPermission("system:user:role:delete");
        }

        if (!addedIds.isEmpty()) {
            List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                    .select(Role::getId)
                    .in(Role::getId, addedIds)
                    .last("FOR UPDATE"));
            if (roles.size() != addedIds.size()) {
                throw new BusinessException(404, "角色不存在");
            }
            List<UserRole> grants = addedIds.stream()
                    .map(roleId -> UserRole.builder().userId(userId).roleId(roleId).build())
                    .toList();
            saveBatch(grants);
        }
        if (removedIds.isEmpty()) {
            return;
        }
        lambdaUpdate()
                .eq(UserRole::getUserId, userId)
                .in(UserRole::getRoleId, removedIds)
                .remove();

        Long operatorId = admin.getLoginIdAsLong();
        if (userId.equals(operatorId)) {
            List<String> permissions = admin.getPermissionList();
            boolean canManageRoles = permissions.containsAll(List.of("admin:access", "system:user:role:add"));
            if (!canManageRoles) {
                throw new BusinessException(409, "请保留本人的后台入口和角色分配权限");
            }
        }
    }
}
