package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.LoginDTO;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.enumeration.DataScope;
import com.xuan.enumeration.SessionClient;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.OAuthMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.PasswordHasher;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.security.SessionCredentials;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.IAuthService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.utils.IpUtil;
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
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * 登录认证、会话签发与设备管理。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final IAccountService accountService;
    private final SessionCredentials sessionCredentials;
    private final OAuthMapper oAuthMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IpUtil ipUtil;
    private final Clock databaseClock;
    private final ICaptchaService captchaService;
    private final PasswordHasher passwordHasher;
    private final UserMapper userMapper;

    @Override
    public SessionVO login(
            LoginDTO loginDTO, SessionClient client,
            HttpServletRequest request, HttpServletResponse response) {
        // 1. 每次登录都要用新的图形码，发邮件时用过的不能重复用。
        captchaService.checkImageCaptcha(request, client);

        // 2. 两种凭据只能选一组，查不到账号和密码错误都按登录失败处理。
        String username = loginDTO.getUsername();
        String password = loginDTO.getPassword();
        String email = loginDTO.getEmail();
        String code = loginDTO.getEmailCode();
        LambdaQueryWrapper<SysUser> query = new LambdaQueryWrapper<>();
        if (username != null && password != null && email == null && code == null) {
            passwordHasher.validate(password);
            query.select(SysUser::getUserId, SysUser::getPasswordHash).eq(SysUser::getUsername, username);
        } else if (email != null && code != null && username == null && password == null) {
            captchaService.checkLoginCode(email, code, client);
            query.select(SysUser::getUserId).eq(SysUser::getEmail, email);
        } else {
            throw new IllegalArgumentException("请提供一种完整的登录凭据");
        }

        // 3. 登录监听器统一检查账号状态和当前终端的入口权限。
        SysUser user = userMapper.selectOne(query);
        if (user == null || (password != null && !passwordHasher.matches(password, user.getPasswordHash()))) {
            throw AuthException.failed();
        }
        return createSession(user.getUserId(), client, null, request, response);
    }

    @Override
    public SessionVO createSession(
            long userId, SessionClient client, Long bindingId,
            HttpServletRequest request, HttpServletResponse response) {
        // 1. 登录监听器刷新账号授权并核验入口，失败时撤销刚签发的令牌。
        String token = StpUtil.createLoginSession(userId, new SaLoginParameter()
                .setDeviceType(client.getDevice())
                .setTerminalExtra("platformLogin", bindingId != null)
                .setTimeout(client.getExpiresIn()));
        try {
            // 2. 仅更新仍启用账号的登录信息，不覆盖并发修改的个人资料。
            String ip = request.getRemoteAddr();
            SysUser login = SysUser.builder()
                    .lastLoginTime(LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS))
                    .lastLoginIp(ip)
                    .lastLoginLocation(ipUtil.getIpLocation(ip))
                    .build();
            if (userMapper.update(login, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId)
                    .eq(SysUser::getStatus, 1)) != 1) {
                throw new NotPermissionException("account:enabled");
            }

            // 3. 令牌签发前若解绑已提交，不能把新会话交给旧身份。
            if (bindingId != null && !oAuthMapper.exists(new LambdaQueryWrapper<SysUserOAuth>()
                    .eq(SysUserOAuth::getOauthId, bindingId)
                    .eq(SysUserOAuth::getUserId, userId))) {
                throw AuthException.notBound();
            }
            AccountVO account = accountService.getAccount(userId, client == SessionClient.BLOG);
            sessionCredentials.writeCookie(response, client, token);
            return SessionVO.builder()
                    .account(account)
                    .expiresIn(client.getExpiresIn())
                    .token(client == SessionClient.ANDROID ? token : null)
                    .build();
        } catch (RuntimeException ex) {
            // 4. 资料或菜单加载失败时也只撤销本次会话。
            StpUtil.logoutByTokenValue(token);
            throw ex;
        }
    }

    @Override
    public void logout(HttpServletResponse response) {
        SessionClient client = SessionClient.fromDevice(StpUtil.getLoginDeviceType());
        StpUtil.logoutByTokenValue(StpUtil.getTokenValue());
        sessionCredentials.writeCookie(response, client, null);
    }

    @Override
    public List<MobileSessionVO> listMobileSessions(Long userId) {
        // 1. 先核对账号范围，再从该账号的手机终端中排除已失效的会话。
        SysUser user = sessionUser(userId);

        // 2. 按每次签发的时间戳排序，展示时再转成配置时区的本地时间。
        ZoneId databaseZone = databaseClock.getZone();
        return mobileTerminals(user).stream()
                .filter(terminal -> isActiveMobile(userId, terminal))
                .sorted(Comparator.comparingLong(SaTerminalInfo::getCreateTime).reversed()
                        .thenComparing(terminal -> DigestUtil.sha256Hex(terminal.getTokenValue())))
                .map(terminal -> MobileSessionVO.builder()
                        .sessionId(DigestUtil.sha256Hex(terminal.getTokenValue()))
                        .authenticatedAt(LocalDateTime.ofInstant(
                                Instant.ofEpochMilli(terminal.getCreateTime()), databaseZone))
                        .expiresAt(LocalDateTime.ofInstant(expiresAt(terminal), databaseZone))
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public void revokeMobileSession(Long userId, String sessionId) {
        // 1. 只比较服务端算出的摘要，不能把请求里的值当作令牌注销。
        SysUser user = sessionUser(userId);
        for (SaTerminalInfo terminal : mobileTerminals(user)) {
            String token = terminal.getTokenValue();
            if (sessionId.equals(DigestUtil.sha256Hex(token)) && isActiveMobile(userId, terminal)) {
                saTokenAuthorization.revokeMobileAfterCommit(token);
                return;
            }
        }

        // 2. 已过期、已撤销和其他账号的会话统一按不存在处理。
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "手机会话不存在");
    }

    @Override
    @Transactional
    public void revokeAllSessions(Long userId) {
        sessionUser(userId);
        saTokenAuthorization.revokeAfterCommit(List.of(userId));
    }

    /**
     * 查看和撤销会话都要检查设备管理权限及账号范围。
     *
     * @param userId 目标账号 ID
     * @return 目标账号及当前状态
     */
    private SysUser sessionUser(Long userId) {
        // 1. 仅限本人的授权不能用来判断其他账号是否存在。
        DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "sys:user:update");
        if (scope == DataScope.SELF && userId != StpUtil.getLoginIdAsLong()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }

        // 2. 只读取核对会话所需的账号 ID 和状态。
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getStatus)
                .eq(SysUser::getUserId, userId));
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
