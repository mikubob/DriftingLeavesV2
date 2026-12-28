package com.xuan.service.site.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 站点后台的权限检查，配置和友链按操作授权，名片和展示列表还要求全部范围。
 */
@Component
@RequiredArgsConstructor
class SiteAccess {

    private final SaTokenAuthorization saTokenAuthorization;

    /**
     * 核对后台入口和操作所需的每一项权限。
     *
     * @param permissions 操作权限，专用排序读取还要传编辑权限
     */
    void checkAll(String... permissions) {
        if (saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permissions) != DataScope.ALL) {
            throw new NotPermissionException(permissions[0]);
        }
    }

    /**
     * 配置和友链按操作授权，允许本人范围。
     *
     * @param permission 本次写入的操作权限
     */
    void check(String permission) {
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permission);
    }
}
