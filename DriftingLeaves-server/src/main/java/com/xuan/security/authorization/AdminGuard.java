package com.xuan.security.authorization;

import com.xuan.exception.AuthException;
import com.xuan.mapper.RoleMapper;
import com.xuan.security.SecurityConst;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 最后管理员保护，写入前锁定角色，整批写入后在同一事务中核对授权。
 */
@Component
@RequiredArgsConstructor
public class AdminGuard {

    /** 恢复后台入口、账号和授权管理所需的最小权限集合。 */
    private static final Set<String> REQUIRED = Set.of(
            SecurityConst.ADMIN_ACCESS,
            "sys:user:query", "sys:user:create", "sys:user:update", "sys:user:assignRole",
            "sys:role:query", "sys:role:create", "sys:role:update", "sys:role:delete", "sys:role:grant",
            "sys:menu:query", "sys:menu:create", "sys:menu:update", "sys:menu:delete",
            "sys:permission:query", "sys:permission:create", "sys:permission:update", "sys:permission:delete");

    private final RoleMapper roleMapper;

    /**
     * 串行执行可能改变管理员授权的写操作。
     *
     * @return 当前数据库中的管理员角色 ID
     */
    public Long lockAdminRole() {
        Long roleId = roleMapper.lockAdminRole();
        if (roleId == null) {
            throw AuthException.lastAdmin();
        }
        return roleId;
    }

    /**
     * 从数据库读取写入后的账号和角色授权，不使用当前登录人的会话缓存。
     *
     * @param roleId 已锁定的管理员角色 ID
     */
    public void checkLastAdmin(Long roleId) {
        if (roleMapper.selectActiveAdminForUpdate(roleId) == null
                || !roleMapper.selectPermissionCodesForUpdate(roleId).containsAll(REQUIRED)) {
            throw AuthException.lastAdmin();
        }
    }
}
