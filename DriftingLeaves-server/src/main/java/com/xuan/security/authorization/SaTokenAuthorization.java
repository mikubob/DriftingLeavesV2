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
 * Sa-Token 鉴权入口，按请求从数据库读取角色、权限及各项操作的数据范围。
 */
@Component
@RequiredArgsConstructor
public class SaTokenAuthorization extends SaTokenListenerForSimple implements StpInterface {

    private final SaTokenGrantCache saTokenGrantCache;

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
        // 1. Sa-Token 会通知所有监听器，只处理当前应用自己的登录。
        if (SaManager.getStpInterface() != this || !StpUtil.TYPE.equals(loginType)) {
            return;
        }

        // 2. 令牌刚签发，再确认账号仍然可用。
        try {
            Grants grants = grantsForLogin(loginId);
            if (!grants.isEnabled()) {
                throw new NotPermissionException("account:enabled");
            }

            // 3. 管理网页和 Android 都要检查后台入口权限，博客登录不需要。
            String device = parameter.getDeviceType();
            if (("admin".equals(device) || "android".equals(device))
                    && !grants.getPermissions().containsKey(SecurityConst.ADMIN_ACCESS)) {
                throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
            }
        } catch (RuntimeException ex) {
            // 4. 检查失败只撤销这次签发的令牌，不影响其他设备。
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

        // 2. 此处只检查账号是否启用。没有角色的账号仍可访问仅要求登录的接口。
        if (!saTokenGrantCache.get(userId).isEnabled()) {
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
        return grantsForLogin(loginId).getRoles();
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
        Grants grants = grantsForLogin(loginId);
        return List.copyOf(grants.getPermissions().keySet());
    }

    /**
     * Sa-Token 回调可能传入账号主键或它的文本形式，统一按账号 ID 读取授权。
     *
     * @param loginId 当前登录标识
     * @return 此账号在本次请求中的有效授权
     */
    private Grants grantsForLogin(Object loginId) {
        long userId = loginId instanceof Long id ? id : Long.parseLong(loginId.toString());
        return saTokenGrantCache.get(userId);
    }

    /**
     * 查询指定操作的数据范围，范围为 SELF 时还需按当前用户 ID 过滤。
     *
     * @param permission 操作权限码
     * @return 当前账号在该操作下的数据范围
     * @throws NotPermissionException 当前账号未获授该操作权限
     */
    public DataScope dataScope(String permission) {
        Grants grants = saTokenGrantCache.get(StpUtil.getLoginIdAsLong());
        DataScope scope = grants.getPermissions().get(permission);
        if (scope == null) {
            throw new NotPermissionException(permission);
        }
        return scope;
    }

    /**
     * 同时需要多项权限时，按其中最小的数据范围处理。
     *
     * @param first 第一项操作权限码
     * @param others 其余操作权限码
     * @return 全部操作共同允许的数据范围
     * @throws NotPermissionException 未获授任一必需权限
     */
    public DataScope dataScope(String first, String... others) {
        // 1. 先取第一项权限的范围，缺少权限会直接拒绝。
        DataScope scope = dataScope(first);

        // 2. 任何一项只限本人，整个操作就只限本人。即使范围已确定，也要查完其余权限。
        for (String permission : others) {
            if (dataScope(permission) == DataScope.SELF) {
                scope = DataScope.SELF;
            }
        }
        return scope;
    }

    /**
     * 站点级资源的后台入口和每项操作都要有全站范围。
     *
     * @param permissions 当前操作或组合操作所需的权限码
     */
    public void requireAdminAll(String... permissions) {
        if (dataScope(SecurityConst.ADMIN_ACCESS, permissions) != DataScope.ALL) {
            throw new NotPermissionException(permissions[0]);
        }
    }
}
