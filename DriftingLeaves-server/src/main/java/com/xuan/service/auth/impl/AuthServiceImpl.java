package com.xuan.service.auth.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.dto.auth.LoginDTO;
import com.xuan.entity.SysUser;
import com.xuan.exception.AuthException;
import com.xuan.mapper.UserMapper;
import com.xuan.security.password.PasswordHasher;
import com.xuan.security.session.SessionClient;
import com.xuan.service.auth.IAuthService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.auth.ISessionService;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * 登录认证服务实现类。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final ICaptchaService captchaService;
    private final PasswordHasher passwordHasher;
    private final UserMapper userMapper;
    private final ISessionService sessionService;

    /**
     * 校验登录凭据并创建当前终端的会话。
     *
     * @param dto 登录参数
     * @param client 登录终端
     * @param request 当前请求
     * @param response 用于写入网页会话的响应
     * @return 登录结果
     */
    @Override
    public SessionVO login(LoginDTO dto, SessionClient client, HttpServletRequest request, HttpServletResponse response) {
        // 1. 发码时使用的图形码不能再次登录，两组凭据不能混传。
        captchaService.checkImage(request, client);
        SysUser user;
        if (dto.getUsername() != null && dto.getPassword() != null
                && dto.getEmail() == null && dto.getEmailCode() == null) {
            user = byPassword(dto.getUsername(), dto.getPassword());
        } else if (dto.getEmail() != null && dto.getEmailCode() != null
                && dto.getUsername() == null && dto.getPassword() == null) {
            user = byEmail(dto.getEmail(), dto.getEmailCode(), client);
        } else {
            throw new IllegalArgumentException("请提供一种完整的登录凭据");
        }

        // 2. 密码和邮件码登录共用账号状态、后台入口及会话签发规则。
        return sessionService.login(user.getUserId(), client, request, response);
    }

    /**
     * 校验邮件码，按发码时的邮箱查询账号。
     *
     * @param email 归一化的邮箱
     * @param code 登录邮件码
     * @param client 登录终端
     * @return 邮箱绑定的账号
     */
    private SysUser byEmail(String email, String code, SessionClient client) {
        captchaService.checkLoginCode(email, code, client);
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email));
        if (user == null) {
            throw AuthException.failed();
        }
        return user;
    }

    /**
     * 校验密码长度和 BCrypt 字节上限，不对密码做去空白处理。
     *
     * @param username 登录名
     * @param password 原始密码
     * @return 已通过密码校验的账号
     */
    private SysUser byPassword(String username, String password) {
        int length = password.codePointCount(0, password.length());
        if (length < 8 || length > 64 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("密码长度不合法");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null || !passwordHasher.matches(password, user.getPasswordHash())) {
            throw AuthException.failed();
        }
        return user;
    }
}
