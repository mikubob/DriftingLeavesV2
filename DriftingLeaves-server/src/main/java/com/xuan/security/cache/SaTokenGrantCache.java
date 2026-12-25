package com.xuan.security.cache;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.security.model.DataScope;
import com.xuan.security.model.Grants;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 登录时加载授权，账号的所有终端共享 SaSession 中的同一份授权信息。 */
@Component
@RequiredArgsConstructor
public class SaTokenGrantCache {

    private static final String SESSION_KEY = "drifting-leaves:grants";
    private static final String VERSION_PREFIX = "drifting-leaves:grants:version:";

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${authorization.cache-ttl}")
    private Duration grantCacheTtl;

    private String grantsSql;

    @Value("classpath:sql/sa_token_grants.sql")
    void loadGrantsSql(Resource grantsSqlResource) throws IOException {
        this.grantsSql = grantsSqlResource.getContentAsString(StandardCharsets.UTF_8);
    }

    /** 登录时强制刷新已有账号会话，不为已注销账号重建会话。 */
    public Grants initialize(long userId) {
        SaSession session = StpUtil.getSessionByLoginId(userId, false);
        if (session == null) {
            throw new IllegalStateException("登录会话不存在");
        }
        return refresh(userId, session);
    }

    /** 同一请求内，路径校验、权限注解和数据范围判断共用一次 Redis 读取结果。 */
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

    /** 授权版本独立过期，不改变登录令牌的有效期。 */
    private Grants refresh(long userId, SaSession session) {
        // 1. 先设置版本再查库。期间若发生撤权，旧查询结果无法恢复已删除的版本。
        String version = UUID.randomUUID().toString();
        stringRedisTemplate.opsForValue().set(VERSION_PREFIX + userId, version, grantCacheTtl);

        // 2. 只缓存授权字段，显式序列化以保留角色列表和数据范围的类型。
        Grants grants = jdbcTemplate.query(grantsSql, (ResultSet rows) -> readGrants(rows, version), userId);
        session.set(SESSION_KEY, objectMapper.writeValueAsString(grants));
        return grants;
    }

    /** 变更角色或授权时传入受影响的用户 ID。回滚时保留原授权缓存。 */
    public void invalidateAfterCommit(Collection<Long> userIds) {
        // 1. 先保存去重后的用户 ID，避免回调执行时调用方已修改原集合。
        Set<Long> affected = Set.copyOf(userIds);
        if (affected.isEmpty()) {
            return;
        }

        // 2. 等写入提交再失效，避免其他终端在提交前重新读到旧权限。
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate(affected);
                }
            });
        } else {
            invalidate(affected);
        }
    }

    /** 清除授权版本和本次请求内的副本，保留各终端的登录态。 */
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

    /** 禁用或删除账号后调用，撤销该账号的所有终端会话。 */
    public void revokeAccount(long userId) {
        StpUtil.logout(userId);
        invalidate(Set.of(userId));
    }

    /** 将五表关联查询结果合并为该账号的授权信息。 */
    private Grants readGrants(ResultSet rows, String version) throws SQLException {
        boolean enabled = false;
        Set<String> roles = new LinkedHashSet<>();
        Map<String, DataScope> permissions = new HashMap<>();
        while (rows.next()) {
            // 1. 启用账号即使没有分配角色，也能通过登录状态校验。
            enabled = true;
            String role = rows.getString("role_code");
            if (role != null) {
                roles.add(role);
            }

            // 2. 只合并相同操作的范围，防止其他权限的 ALL 扩大本项授权。
            String code = rows.getString("permission_code");
            if (code == null) {
                continue;
            }
            if ("ALL".equals(rows.getString("data_scope"))) {
                permissions.put(code, DataScope.ALL);
            } else {
                permissions.putIfAbsent(code, DataScope.SELF);
            }
        }
        return new Grants(version, enabled, List.copyOf(roles), Map.copyOf(permissions));
    }
}
