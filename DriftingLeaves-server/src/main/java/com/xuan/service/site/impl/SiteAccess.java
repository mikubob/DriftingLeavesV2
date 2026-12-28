package com.xuan.service.site.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 站点后台的权限检查，配置和友链按操作授权，名片和展示列表还要求全部范围。
 */
@Component
@RequiredArgsConstructor
class SiteAccess {

    private final AdminGuard adminGuard;
    private final SaTokenGrantCache saTokenGrantCache;
    private final SaTokenAuthorization saTokenAuthorization;

    /**
     * 核对后台入口和读取所需的每一项权限。
     *
     * @param permissions 查询权限，专用排序读取还要传编辑权限
     */
    void checkAll(String... permissions) {
        if (saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permissions) != DataScope.ALL) {
            throw new NotPermissionException(permissions[0]);
        }
    }

    /**
     * 先等授权变更提交，再查写权限。共用这把锁也能防止完整排序期间增删记录。
     *
     * @param permission 本次写入的操作权限
     * @param requireAll 是否要求入口和操作均为全部范围
     */
    void lockForWrite(String permission, boolean requireAll) {
        // 1. 沿用账号管理的锁顺序，等锁期间操作者可能已被停用或撤权。
        adminGuard.lockRecoveryPermissions();
        saTokenGrantCache.clearRequestGrants(StpUtil.getLoginIdAsLong());

        // 2. 不沿用进入 Controller 时的授权，未通过检查前不读写业务目标。
        DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permission);
        if (requireAll && scope != DataScope.ALL) {
            throw new NotPermissionException(permission);
        }
    }
}
