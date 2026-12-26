package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.entity.SysUser;
import com.xuan.mapper.UserMapper;
import com.xuan.security.session.SessionClient;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ISessionService;
import com.xuan.utils.IpUtil;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 登录会话服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements ISessionService {

    private final IAccountService accountService;
    private final SessionCredentials credentials;
    private final UserMapper userMapper;
    private final IpUtil ipUtil;
    private final Clock clock;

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
            String ip = ipUtil.getClientIp(request);
            SysUser login = SysUser.builder()
                    .lastLoginTime(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS))
                    .lastLoginIp(ip)
                    .lastLoginLocation(ipUtil.getIpLocation(ip))
                    .build();
            if (userMapper.update(login, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId).eq(SysUser::getStatus, 1)) != 1) {
                throw new NotPermissionException("account:enabled");
            }
            AccountVO account = accountService.account(userId, client == SessionClient.BLOG);
            credentials.writeCookie(response, client, token);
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
        credentials.writeCookie(response, client, null);
    }
}
