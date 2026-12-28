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
     * 整批修改后，检查本事务中是否仍有一个账号能独立管理系统。
     */
    public void checkLastAdmin() {
        // 1. 用固定清单核对启用授权。字典缺项或权限停用时，没有账号能凑齐清单。
        Set<String> required = SecurityConst.RECOVERY_PERMISSIONS;
        Map<Long, Set<String>> accounts = new HashMap<>();
        for (GrantRow row : roleMapper.listRecoveryGrants(required)) {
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
