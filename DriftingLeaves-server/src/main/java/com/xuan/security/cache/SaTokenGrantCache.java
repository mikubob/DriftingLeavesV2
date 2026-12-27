package com.xuan.security.cache;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.model.DataScope;
import com.xuan.security.model.GrantRow;
import com.xuan.security.model.Grants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 仅在当前请求内复用 MySQL 授权。Redis 会话只提供登录身份。
 */
@Component
@RequiredArgsConstructor
public class SaTokenGrantCache {

    private static final String REQUEST_PREFIX = SaTokenGrantCache.class.getName() + ".";

    private final UserMapper userMapper;

    /**
     * 路径、注解和数据范围共用一次查询。非 HTTP 场景每次读取数据库。
     *
     * @param userId 待查询的账号 ID
     * @return 当前有效授权
     */
    public Grants get(long userId) {
        // 1. 同一次请求里，入口检查和具体操作共用查询结果。按账号分开，避免拿错权限。
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        String key = REQUEST_PREFIX + userId;
        if (request != null && request.getAttribute(key, RequestAttributes.SCOPE_REQUEST) instanceof Grants cached) {
            return cached;
        }

        // 2. 首次使用时查数据库。请求结束后这份结果就失效，下次能读到新授权。
        Grants grants = buildGrants(userMapper.listGrants(userId));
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

    /**
     * 将五表关联查询结果合并为该账号的授权信息。
     *
     * @param rows 当前账号关联的角色和权限明细
     * @return 合并后的账号状态、角色码及各操作的数据范围
     */
    private Grants buildGrants(List<GrantRow> rows) {
        Set<String> roles = new LinkedHashSet<>();
        Map<String, DataScope> permissions = new HashMap<>();
        for (GrantRow row : rows) {
            // 1. 角色即使还没分配权限，也要出现在账号的角色列表里。
            String role = row.getRoleCode();
            if (role != null) {
                roles.add(role);
            }

            // 2. 按权限码分别计算范围。比如查文章能看全部，改文章仍可能只限本人。
            String code = row.getPermissionCode();
            if (code == null) {
                continue;
            }

            // 3. 同一项权限先后拿到 ALL 和 SELF 时，保留范围更大的 ALL。
            if ("ALL".equals(row.getDataScope())) {
                permissions.put(code, DataScope.ALL);
            } else {
                permissions.putIfAbsent(code, DataScope.SELF);
            }
        }

        // 4. 查询保留了没有角色的启用账号，所以只有查不到记录才表示账号不可用。
        return new Grants(!rows.isEmpty(), List.copyOf(roles), Map.copyOf(permissions));
    }
}
