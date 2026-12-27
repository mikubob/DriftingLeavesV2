package com.xuan.service.auth.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.dto.auth.LoginDTO;
import com.xuan.entity.system.SysUser;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.UserMapper;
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
        // 1. 每次登录都要用新的图形码，发邮件时用过的不能重复用。
        captchaService.checkImage(request, client);

        // 2. 用户名和密码、邮箱和验证码只能选一组，不能混着传。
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

        // 3. 两种方式验证通过后，都要检查账号状态和当前终端的入口权限。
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
        passwordHasher.validate(password);
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));

        // 账号不存在和密码错误返回相同提示，避免泄露用户名是否存在。
        if (user == null || !passwordHasher.matches(password, user.getPasswordHash())) {
            throw AuthException.failed();
        }
        return user;
    }
}
