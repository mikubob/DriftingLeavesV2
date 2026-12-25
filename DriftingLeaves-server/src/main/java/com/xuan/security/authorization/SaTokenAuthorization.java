package com.xuan.security.authorization;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListenerForSimple;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.security.model.Grants;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Sa-Token 鉴权入口。使用账号会话中的角色、权限和数据范围，不从菜单或角色名推断权限。 */
@Component
@RequiredArgsConstructor
public class SaTokenAuthorization extends SaTokenListenerForSimple implements StpInterface {

    private final SaTokenGrantCache satokenGrantCache;

    /** 新令牌签发后加载账号授权，登录接口无需重复装配权限。 */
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
        } catch (RuntimeException ex) {
            StpUtil.logoutByTokenValue(token);
            throw ex;
        }
    }

    /** Spring 上下文关闭时移除对应的全局监听器。 */
    @PreDestroy
    public void unregister() {
        SaTokenEventCenter.removeListener(this);
    }

    /** 校验登录状态和账号状态。 */
    public void checkActiveLogin() {
        // 1. 未登录或令牌失效时，由 Sa-Token 抛出未登录异常。
        long userId = StpUtil.getLoginIdAsLong();

        // 2. 账号即使没有角色，只要处于启用状态也可以访问登录接口。
        if (!satokenGrantCache.get(userId).isEnabled()) {
            throw new NotPermissionException("account:enabled");
        }
    }

    /** 供 @SaCheckRole 使用，只读取本站登录类型的角色。 */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        if (!StpUtil.TYPE.equals(loginType)) {
            return List.of();
        }
        return satokenGrantCache.get(Long.parseLong(loginId.toString())).getRoles();
    }

    /** 供 @SaCheckPermission 使用，按传入的账号 ID 获取权限码。 */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (!StpUtil.TYPE.equals(loginType)) {
            return List.of();
        }
        Grants grants = satokenGrantCache.get(Long.parseLong(loginId.toString()));
        return List.copyOf(grants.getPermissions().keySet());
    }

    /** 返回 SELF 时，业务查询还需按当前用户 ID 过滤。 */
    public DataScope dataScope(String permission) {
        Grants grants = satokenGrantCache.get(StpUtil.getLoginIdAsLong());
        DataScope scope = grants.getPermissions().get(permission);
        if (scope == null) {
            throw new NotPermissionException(permission);
        }
        return scope;
    }
}
