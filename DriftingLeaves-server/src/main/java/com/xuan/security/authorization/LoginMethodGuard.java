package com.xuan.security.authorization;

import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.OAuthMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.properties.OAuthProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

/**
 * 个人中心共用的近期认证和最后登录方式检查。
 */
@Component
@RequiredArgsConstructor
public class LoginMethodGuard {

    private final Clock databaseClock;
    private final OAuthProperties oAuthProperties;
    private final OAuthMapper oAuthMapper;
    private final UserMapper userMapper;

    /**
     * 仅当前令牌的签发时间有效，不使用账号最近一次登录时间。
     *
     * @return 本次是否由第三方平台完成认证
     */
    public boolean checkRecentLogin() {
        SaTerminalInfo terminal = StpUtil.getTerminalInfo();
        long now = databaseClock.millis();
        if (terminal == null || terminal.getCreateTime() > now
                || now - terminal.getCreateTime() > Duration.ofMinutes(5).toMillis()) {
            throw AuthException.reauthRequired();
        }
        return Boolean.TRUE.equals(terminal.getExtra("platformLogin"));
    }

    /**
     * 在账号变更后复查剩余登录方式，不能用邮箱或停用平台兜底。
     *
     * @param userId 本人账号 ID
     */
    public void checkRemainingMethods(long userId) {
        if (userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .isNotNull(SysUser::getPasswordHash))) {
            return;
        }
        List<String> sources = oAuthProperties.enabledSources();
        if (sources.isEmpty() || !oAuthMapper.exists(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getUserId, userId)
                .in(SysUserOAuth::getSource, sources))) {
            throw AuthException.lastLoginMethod();
        }
    }
}
