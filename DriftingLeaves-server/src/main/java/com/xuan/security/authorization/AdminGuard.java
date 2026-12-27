package com.xuan.security.authorization;

import com.xuan.exception.AuthException;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.model.GrantRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 修改账号、角色或权限时，确保至少还有一位管理员。
 */
@Component
@RequiredArgsConstructor
public class AdminGuard {

    private final RoleMapper roleMapper;

    /**
     * 锁定管理所需的权限，避免两个管理员同时撤权时，都以为对方还能管理。
     *
     * @return 本事务必须保留的权限码集合
     */
    public Set<String> lockRecoveryPermissions() {
        // 1. 先锁清单里的全部权限，再锁账号或角色。停用项也要锁，方便本次重新启用。
        Set<String> required = SecurityConst.RECOVERY_PERMISSIONS;
        Set<String> locked = Set.copyOf(roleMapper.lockRecoveryPermissions(required));

        // 2. 字典缺一项就拒绝修改，不能把缺失的权限当成可选项。
        if (!locked.equals(required)) {
            throw AuthException.lastAdmin();
        }
        return required;
    }

    /**
     * 整批修改后，检查是否还剩至少一个具备完整权限的管理员。
     *
     * @param required 写入前锁定的恢复权限
     */
    public void checkLastAdmin(Set<String> required) {
        // 1. 读取这批修改后的结果，只看启用账号通过 ALL 角色拿到的权限。
        Map<Long, Set<String>> accounts = new HashMap<>();
        for (GrantRow row : roleMapper.listRecoveryGrantsForUpdate(required)) {
            // 2. 同一账号的几个角色可以互补，重复的权限只算一次。
            Set<String> permissions = accounts.computeIfAbsent(row.getUserId(), id -> new HashSet<>());
            permissions.add(row.getPermissionCode());

            // 3. 只要有一个账号能独立管理系统，就允许本次修改。
            if (permissions.size() == required.size() && permissions.containsAll(required)) {
                return;
            }
        }
        throw AuthException.lastAdmin();
    }
}
