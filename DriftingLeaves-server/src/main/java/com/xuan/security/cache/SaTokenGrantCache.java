package com.xuan.security.cache;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.mapper.GrantMapper;
import com.xuan.security.model.DataScope;
import com.xuan.security.model.GrantRow;
import com.xuan.security.model.Grants;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 账号授权缓存，同一账号的各终端共享 SaSession 中的角色、权限和数据范围。
 */
@Component
@RequiredArgsConstructor
public class SaTokenGrantCache {

    private static final String SESSION_KEY = "drifting-leaves:grants";
    private static final String VERSION_PREFIX = "drifting-leaves:grants:version:";

    private final GrantMapper grantMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${authorization.cache-ttl}")
    private Duration grantCacheTtl;

    /**
     * 登录时强制刷新已有账号会话，不为已注销账号重建会话。
     *
     * @param userId 登录账号 ID
     * @return 从数据库重新加载的授权信息
     * @throws IllegalStateException 登录会话已失效
     */
    public Grants initialize(long userId) {
        SaSession session = StpUtil.getSessionByLoginId(userId, false);
        if (session == null) {
            throw new IllegalStateException("登录会话不存在");
        }
        Grants grants = refresh(userId, session);
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.setAttribute(VERSION_PREFIX + userId, grants, RequestAttributes.SCOPE_REQUEST);
        }
        return grants;
    }

    /**
     * 同一请求内，路径校验、权限注解和数据范围判断共用一次 Redis 读取结果。
     *
     * @param userId 待查询的账号 ID
     * @return 当前请求可用的账号授权信息
     */
    public Grants get(long userId) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        String key = VERSION_PREFIX + userId;
        if (request != null && request.getAttribute(key, RequestAttributes.SCOPE_REQUEST) instanceof Grants cached) {
            return cached;
        }
        Grants grants = readSession(userId);
        if (request != null) {
            request.setAttribute(key, grants, RequestAttributes.SCOPE_REQUEST);
        }
        return grants;
    }

    /**
     * 核对账号会话中的授权版本，缺失或过期时重新查询数据库。
     *
     * @param userId 待查询的账号 ID
     * @return 当前有效授权，会话不存在时返回停用状态和空授权
     */
    private Grants readSession(long userId) {
        // 1. 只读取已有会话，避免为已注销的用户创建空会话。
        SaSession session = StpUtil.getSessionByLoginId(userId, false);
        if (session == null) {
            return new Grants("", false, List.of(), Map.of());
        }

        // 2. 授权版本有效时直接返回，正常请求不查询 MySQL。
        if (session.get(SESSION_KEY) instanceof String value) {
            Grants grants = objectMapper.readValue(value, Grants.class);
            String version = stringRedisTemplate.opsForValue().get(VERSION_PREFIX + userId);
            if (version != null && version.equals(grants.getVersion())) {
                return grants;
            }
        }

        // 3. 旧会话没有授权、版本过期或被主动清除时，重新加载。
        return refresh(userId, session);
    }

    /**
     * 生成新的授权版本并将查询结果写入已有会话。
     *
     * @param userId 待刷新授权的账号 ID
     * @param session 账号当前会话
     * @return 包含新版本号的授权信息
     */
    private Grants refresh(long userId, SaSession session) {
        // 1. 先设置版本再查库。期间若发生撤权，旧查询结果无法恢复已删除的版本。
        String version = UUID.randomUUID().toString();
        stringRedisTemplate.opsForValue().set(VERSION_PREFIX + userId, version, grantCacheTtl);

        // 2. 只缓存授权字段，显式序列化以保留角色列表和数据范围的类型。
        Grants grants = buildGrants(grantMapper.listGrants(userId), version);
        session.set(SESSION_KEY, objectMapper.writeValueAsString(grants));
        return grants;
    }

    /**
     * 事务提交后清除受影响账号的授权缓存，保留各终端登录状态。
     *
     * @param userIds 受影响的账号 ID
     */
    public void invalidateAfterCommit(Collection<Long> userIds) {
        afterCommit(userIds, false);
    }

    /**
     * 授权发生变化时，提交后同时撤销受影响账号的全部终端会话和授权版本。
     *
     * @param userIds 变更前收集的账号 ID
     */
    public void revokeAfterCommit(Collection<Long> userIds) {
        afterCommit(userIds, true);
    }

    /**
     * 保留只刷新授权的调用方式，按业务需要决定是否注销会话。
     *
     * @param userIds 受影响的账号 ID
     * @param revoke 是否同时注销会话
     */
    private void afterCommit(Collection<Long> userIds, boolean revoke) {
        // 1. 先保存去重后的用户 ID，避免回调执行时调用方已修改原集合。
        Set<Long> affected = Set.copyOf(userIds);
        if (affected.isEmpty()) {
            return;
        }

        // 2. 等写入提交再失效，避免其他终端在提交前重新读到旧权限。
        Runnable action = () -> {
            invalidate(affected);
            if (revoke) {
                affected.forEach(id -> StpUtil.logout(id));
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                /**
                 * 仅在事务成功提交后执行授权失效和可选的会话注销操作。
                 */
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /**
     * 清除授权版本和本次请求内的副本，保留各终端的登录态。
     *
     * @param userIds 需要重新加载授权的账号 ID
     */
    private void invalidate(Set<Long> userIds) {
        List<String> keys = userIds.stream().map(id -> VERSION_PREFIX + id).toList();
        stringRedisTemplate.delete(keys);
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            for (String key : keys) {
                request.removeAttribute(key, RequestAttributes.SCOPE_REQUEST);
            }
        }
    }

    /**
     * 禁用或删除账号后调用，撤销该账号的所有终端会话。
     *
     * @param userId 被停用或删除的账号 ID
     */
    public void revokeAccount(long userId) {
        StpUtil.logout(userId);
        invalidate(Set.of(userId));
    }

    /**
     * 将五表关联查询结果合并为该账号的授权信息。
     *
     * @param rows 当前账号关联的角色和权限明细
     * @param version 本次授权版本号
     * @return 合并后的账号状态、角色码及各操作的数据范围
     */
    private Grants buildGrants(List<GrantRow> rows, String version) {
        Set<String> roles = new LinkedHashSet<>();
        Map<String, DataScope> permissions = new HashMap<>();
        for (GrantRow row : rows) {
            // 1. 即使角色没有操作权限，也须保留角色码。
            String role = row.roleCode();
            if (role != null) {
                roles.add(role);
            }

            // 2. 只合并相同操作的范围，防止其他权限的 ALL 扩大本项授权。
            String code = row.permissionCode();
            if (code == null) {
                continue;
            }
            if ("ALL".equals(row.dataScope())) {
                permissions.put(code, DataScope.ALL);
            } else {
                permissions.putIfAbsent(code, DataScope.SELF);
            }
        }
        return new Grants(version, !rows.isEmpty(), List.copyOf(roles), Map.copyOf(permissions));
    }
}
