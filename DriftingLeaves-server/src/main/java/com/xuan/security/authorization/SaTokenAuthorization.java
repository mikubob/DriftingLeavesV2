package com.xuan.security.authorization;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListenerForSimple;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.security.SecurityConst;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.security.model.Grants;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 鉴权入口，从账号会话读取角色、权限及各项操作的数据范围。
 */
@Component
@RequiredArgsConstructor
public class SaTokenAuthorization extends SaTokenListenerForSimple implements StpInterface {

    private final SaTokenGrantCache satokenGrantCache;

    /**
     * 新令牌签发后加载账号授权，登录接口无需重复装配权限。
     *
     * @param loginType Sa-Token 登录类型
     * @param loginId 本次登录的账号 ID
     * @param token 本次签发的令牌，初始化失败时撤销
     * @param parameter 包含终端类型的登录参数
     */
    @Override
    public void doLogin(String loginType, Object loginId, String token, SaLoginParameter parameter) {
        // 1. 事件中心全局共享，只有当前生效的鉴权实例处理本站登录。
        if (SaManager.getStpInterface() != this || !StpUtil.TYPE.equals(loginType)) {
            return;
        }

        // 2. 登录时主动刷新权限。初始化失败时撤销本次签发的令牌。
        try {
            Grants grants = satokenGrantCache.initialize(Long.parseLong(loginId.toString()));
            if (!grants.isEnabled()) {
                throw new NotPermissionException("account:enabled");
            }
            String device = parameter.getDeviceType();
            if (("admin".equals(device) || "android".equals(device))
                    && !grants.getPermissions().containsKey(SecurityConst.ADMIN_ACCESS)) {
                throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
            }
        } catch (RuntimeException ex) {
            StpUtil.logoutByTokenValue(token);
            throw ex;
        }
    }

    /**
     * Spring 上下文关闭时移除对应的全局监听器。
     */
    @PreDestroy
    public void unregister() {
        SaTokenEventCenter.removeListener(this);
    }

    /**
     * 检查当前会话是否有效及账号是否启用。
     *
     * @throws NotPermissionException 当前账号已停用或不存在
     */
    public void checkActiveLogin() {
        // 1. 未登录或令牌失效时，由 Sa-Token 抛出未登录异常。
        long userId = StpUtil.getLoginIdAsLong();

        // 2. 账号即使没有角色，只要处于启用状态也可以访问登录接口。
        if (!satokenGrantCache.get(userId).isEnabled()) {
            throw new NotPermissionException("account:enabled");
        }
    }

    /**
     * 为 {@code @SaCheckRole} 提供当前账号的角色码。
     *
     * @param loginId 待查询的账号 ID
     * @param loginType Sa-Token 登录类型
     * @return 账号获授的角色码，其他登录类型返回空列表
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        if (!StpUtil.TYPE.equals(loginType)) {
            return List.of();
        }
        return satokenGrantCache.get(Long.parseLong(loginId.toString())).getRoles();
    }

    /**
     * 为 {@code @SaCheckPermission} 提供当前账号的操作权限。
     *
     * @param loginId 待查询的账号 ID
     * @param loginType Sa-Token 登录类型
     * @return 账号获授的权限码，其他登录类型返回空列表
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (!StpUtil.TYPE.equals(loginType)) {
            return List.of();
        }
        Grants grants = satokenGrantCache.get(Long.parseLong(loginId.toString()));
        return List.copyOf(grants.getPermissions().keySet());
    }

    /**
     * 查询指定操作的数据范围，范围为 SELF 时还需按当前用户 ID 过滤。
     *
     * @param permission 操作权限码
     * @return 当前账号在该操作下的数据范围
     * @throws NotPermissionException 当前账号未获授该操作权限
     */
    public DataScope dataScope(String permission) {
        Grants grants = satokenGrantCache.get(StpUtil.getLoginIdAsLong());
        DataScope scope = grants.getPermissions().get(permission);
        if (scope == null) {
            throw new NotPermissionException(permission);
        }
        return scope;
    }
}
