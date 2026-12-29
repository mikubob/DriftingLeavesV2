package com.xuan.security;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListenerForSimple;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.xuan.constant.SecurityConst;
import com.xuan.enumeration.DataScope;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.system.Grants;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sa-Token 鉴权入口，按请求从数据库读取角色、权限及各项操作的数据范围。
 */
@Component
@RequiredArgsConstructor
public class SaTokenAuthorization extends SaTokenListenerForSimple implements StpInterface {

    private static final String REQUEST_PREFIX = SaTokenAuthorization.class.getName() + ".";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    /** 整批授权变更后至少保留一名可恢复系统的管理员，否则回滚。 */
    public void checkLastAdmin() {
        if (!roleMapper.hasRecoveryAdmin(SecurityConst.RECOVERY_PERMISSIONS)) {
            throw AuthException.lastAdmin();
        }
    }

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
        if (!getGrants(userId).isEnabled()) {
            throw new NotPermissionException("account:enabled");
        }
    }

    /**
     * 后台请求只允许管理端访问。普通登录接口也要复核管理端的后台入口权限。
     *
     * @param adminRequired 是否访问后台路径
     */
    public void checkRequestAccess(boolean adminRequired) {
        checkActiveLogin();
        if ("blog".equals(StpUtil.getLoginDeviceType())) {
            if (adminRequired) {
                throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
            }
            return;
        }
        StpUtil.checkPermission(SecurityConst.ADMIN_ACCESS);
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
        return getGrants(userId);
    }

    /**
     * 按所有必需权限的交集确定操作范围，缺少任意一项都拒绝访问。
     *
     * @param first 第一项权限码
     * @param others 其余必需权限码
     * @return 任一权限仅限本人时返回 SELF，全部为全站权限时返回 ALL
     * @throws NotPermissionException 当前账号缺少必需权限
     */
    public DataScope dataScope(String first, String... others) {
        Map<String, DataScope> permissions = getGrants(StpUtil.getLoginIdAsLong()).getPermissions();
        DataScope scope = requireScope(permissions, first);

        // 即使已经限定本人，也要核对剩余权限是否存在。
        for (String permission : others) {
            if (requireScope(permissions, permission) == DataScope.SELF) {
                scope = DataScope.SELF;
            }
        }
        return scope;
    }

    /**
     * 在本次授权快照中查找操作范围。
     *
     * @param permissions 当前账号的有效权限
     * @param permission 必需的权限码
     * @return 该权限对应的数据范围
     * @throws NotPermissionException 账号未获授指定权限
     */
    private DataScope requireScope(Map<String, DataScope> permissions, String permission) {
        DataScope scope = permissions.get(permission);
        if (scope == null) {
            throw new NotPermissionException(permission);
        }
        return scope;
    }

    /**
     * 后台文章与评论都按文章作者限定数据范围。
     *
     * @param permissions 本次操作要求的权限码
     * @return 入口或操作仅限本人时返回当前账号 ID，全站范围返回 null
     */
    public Long getAllowedAuthorId(String... permissions) {
        return dataScope(SecurityConst.ADMIN_ACCESS, permissions) == DataScope.SELF
                ? StpUtil.getLoginIdAsLong() : null;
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

    /**
     * 路径、注解和数据范围共用一次查询。非 HTTP 场景每次读取数据库。
     *
     * @param userId 待查询的账号 ID
     * @return 当前有效授权
     */
    public Grants getGrants(long userId) {
        // 1. 同一次请求里，入口检查和具体操作共用查询结果。按账号分开，避免拿错权限。
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        String key = REQUEST_PREFIX + userId;
        if (request != null && request.getAttribute(key, RequestAttributes.SCOPE_REQUEST) instanceof Grants cached) {
            return cached;
        }

        // 2. 首次使用时查数据库。请求结束后这份结果就失效，下次能读到新授权。
        Grants grants = Grants.fromRows(userMapper.listGrants(userId));
        if (request != null) {
            request.setAttribute(key, grants, RequestAttributes.SCOPE_REQUEST);
        }
        return grants;
    }

    /**
     * 事务提交后才撤销受影响账号的全部终端会话，回滚时保留登录态。
     *
     * @param userIds 受影响的账号 ID
     */
    public void revokeAfterCommit(Collection<Long> userIds) {
        // 1. 一个账号可能同时被几个角色影响，只需要注销一次。
        Set<Long> affected = Set.copyOf(userIds);
        if (affected.isEmpty()) {
            return;
        }

        // 2. 提交后再注销整批账号，回滚时保留原来的登录状态。
        afterCommit(() -> affected.forEach(this::revokeAccount));
    }

    /**
     * 提交后仅注销已经核对过的手机会话，不影响该账号的其他终端。
     *
     * @param token 从目标账号的手机会话中找到的令牌
     */
    public void revokeMobileAfterCommit(String token) {
        afterCommit(() -> StpUtil.logoutByTokenValue(token));
    }

    /**
     * 有事务时等提交成功再执行，没有事务时直接注销。
     *
     * @param revoke 要执行的注销操作
     */
    private void afterCommit(Runnable revoke) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            revoke.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 事务成功提交后再执行注销，回滚时保留原会话。
             */
            @Override
            public void afterCommit() {
                revoke.run();
            }
        });
    }

    /**
     * 撤销全部终端会话和本请求的授权副本。
     *
     * @param userId 待注销的账号 ID
     */
    public void revokeAccount(long userId) {
        StpUtil.logout(userId);
        clearRequestGrants(userId);
    }

    /**
     * 清除本次请求的授权副本，下次鉴权时重新查库。
     *
     * @param userId 需要重新核对授权的账号 ID
     */
    public void clearRequestGrants(long userId) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.removeAttribute(REQUEST_PREFIX + userId, RequestAttributes.SCOPE_REQUEST);
        }
    }
}
