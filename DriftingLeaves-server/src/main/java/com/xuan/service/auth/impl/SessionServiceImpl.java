package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.entity.system.SysUser;
import com.xuan.integration.geo.IpRegionResolver;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.security.session.SessionClient;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ISessionService;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * 登录会话服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements ISessionService {

    private final IAccountService accountService;
    private final SessionCredentials sessionCredentials;
    private final UserMapper userMapper;
    private final AdminGuard adminGuard;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SaTokenGrantCache saTokenGrantCache;
    private final IpRegionResolver ipRegionResolver;
    private final Clock databaseClock;

    /**
     * 签发当前终端的会话，网页和手机分别传递凭据。
     *
     * @param userId 已通过凭据校验的用户 ID
     * @param client 登录终端
     * @param request 当前请求
     * @param response 当前响应
     * @return 登录结果
     */
    @Override
    public SessionVO login(long userId, SessionClient client, HttpServletRequest request, HttpServletResponse response) {
        // 1. 登录监听器刷新账号授权并核验入口，失败时撤销刚签发的令牌。
        String token = StpUtil.createLoginSession(userId, new SaLoginParameter()
                .setDeviceType(client.getDevice()).setTimeout(client.getExpiresIn()));
        try {
            // 2. 仅更新仍启用账号的登录信息，不覆盖并发修改的个人资料。
            String ip = ipRegionResolver.getClientIp(request);
            SysUser login = SysUser.builder()
                    .lastLoginTime(LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS))
                    .lastLoginIp(ip)
                    .lastLoginLocation(ipRegionResolver.getIpLocation(ip))
                    .build();
            if (userMapper.update(login, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId).eq(SysUser::getStatus, 1)) != 1) {
                throw new NotPermissionException("account:enabled");
            }
            AccountVO account = accountService.account(userId, client == SessionClient.BLOG);
            sessionCredentials.writeCookie(response, client, token);
            return SessionVO.builder()
                    .account(account)
                    .expiresIn(client.getExpiresIn())
                    .token(client == SessionClient.ANDROID ? token : null)
                    .build();
        } catch (RuntimeException ex) {
            // 3. 资料或菜单加载失败时也只撤销本次会话。
            StpUtil.logoutByTokenValue(token);
            throw ex;
        }
    }

    /**
     * 退出当前终端，不影响同一账号的其他会话。
     *
     * @param response 用于清除本站 Cookie 的响应
     */
    @Override
    public void logout(HttpServletResponse response) {
        SessionClient client = SessionClient.fromDevice(StpUtil.getLoginDeviceType());
        StpUtil.logoutByTokenValue(StpUtil.getTokenValue());
        sessionCredentials.writeCookie(response, client, null);
    }

    /**
     * 按每次手机登录的签发时间计算到期时间，其他终端登录不会改变它。
     *
     * @param userId 目标账号 ID
     * @return 最近登录的手机排在前面，没有有效会话时返回空列表
     */
    @Override
    public List<MobileSessionVO> mobileSessions(Long userId) {
        // 1. 先核对账号范围，再从该账号的手机终端中排除已失效的会话。
        SysUser user = sessionUser(userId, false);

        // 2. 按每次签发的时间戳排序，展示时再转成配置时区的本地时间。
        return mobileTerminals(user).stream()
                .filter(terminal -> isActiveMobile(userId, terminal))
                .sorted(Comparator.comparingLong(SaTerminalInfo::getCreateTime).reversed()
                        .thenComparing(terminal -> DigestUtil.sha256Hex(terminal.getTokenValue())))
                .map(terminal -> MobileSessionVO.builder()
                        .sessionId(DigestUtil.sha256Hex(terminal.getTokenValue()))
                        .authenticatedAt(LocalDateTime.ofInstant(
                                Instant.ofEpochMilli(terminal.getCreateTime()), databaseClock.getZone()))
                        .expiresAt(LocalDateTime.ofInstant(expiresAt(terminal), databaseClock.getZone()))
                        .build())
                .toList();
    }

    /**
     * 在目标账号的手机会话中查找摘要，提交后仅注销匹配的令牌。
     *
     * @param userId 目标账号 ID
     * @param sessionId 手机会话摘要
     */
    @Override
    @Transactional
    public void revokeMobile(Long userId, String sessionId) {
        // 1. 只比较服务端算出的摘要，不能把请求里的值当作令牌注销。
        SysUser user = sessionUser(userId, true);
        for (SaTerminalInfo terminal : mobileTerminals(user)) {
            String token = terminal.getTokenValue();
            if (sessionId.equals(DigestUtil.sha256Hex(token)) && isActiveMobile(userId, terminal)) {
                saTokenGrantCache.revokeMobileAfterCommit(token);
                return;
            }
        }

        // 2. 已过期、已撤销和其他账号的会话统一按不存在处理。
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "手机会话不存在");
    }

    /**
     * 核对账号后复用全部终端注销流程，账号没有会话时也可以重复操作。
     *
     * @param userId 目标账号 ID
     */
    @Override
    @Transactional
    public void revokeAll(Long userId) {
        sessionUser(userId, true);
        saTokenGrantCache.revokeAfterCommit(List.of(userId));
    }

    /**
     * 检查设备管理权限及账号范围，撤销时与账号、角色修改保持相同的加锁顺序。
     *
     * @param userId 目标账号 ID
     * @param revoke 是否准备撤销会话
     * @return 目标账号及当前状态
     */
    private SysUser sessionUser(Long userId, boolean revoke) {
        // 1. 等锁期间操作者的权限可能已被收回，不能沿用进入接口时的授权。
        if (revoke) {
            adminGuard.lockRecoveryPermissions();
            saTokenGrantCache.clearRequestGrants(StpUtil.getLoginIdAsLong());
        }

        // 2. 仅限本人的授权不能用来判断其他账号是否存在。
        DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "sys:user:update");
        if (scope == DataScope.SELF && userId != StpUtil.getLoginIdAsLong()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }

        // 3. 撤销前锁定目标，避免与停用、删除账号交错执行。普通查看不加锁。
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getStatus)
                .eq(SysUser::getUserId, userId)
                .last(revoke, "FOR UPDATE"));
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return user;
    }

    /**
     * 只读取目标账号的手机终端，停用账号的残留记录不能再使用。
     *
     * @param user 已核对范围的目标账号
     * @return 手机终端记录，停用或未登录时返回空列表
     */
    private List<SaTerminalInfo> mobileTerminals(SysUser user) {
        if (user.getStatus() != 1) {
            return List.of();
        }
        return StpUtil.getTerminalListByLoginId(user.getUserId(), SessionClient.ANDROID.getDevice());
    }

    /**
     * 同一账号的其他设备可能还在线，终端列表里仍可能留有已过期的记录。
     *
     * @param userId 目标账号 ID
     * @param terminal 该账号的手机终端记录
     * @return 会话未到期且令牌仍属于目标账号时返回 true
     */
    private boolean isActiveMobile(Long userId, SaTerminalInfo terminal) {
        return expiresAt(terminal).isAfter(databaseClock.instant())
                && userId.toString().equals(StpUtil.getLoginIdByToken(terminal.getTokenValue()));
    }

    /**
     * 按手机登录时的固定有效期计算到期时间，查看列表不续期。
     *
     * @param terminal 手机终端记录
     * @return 会话到期时间
     */
    private Instant expiresAt(SaTerminalInfo terminal) {
        return Instant.ofEpochMilli(terminal.getCreateTime()).plusSeconds(SessionClient.ANDROID.getExpiresIn());
    }
}
