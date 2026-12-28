package com.xuan.controller.auth;

import cn.dev33.satoken.stp.StpUtil;
import com.xuan.annotation.RateLimit;
import com.xuan.dto.auth.EmailCodeDTO;
import com.xuan.dto.auth.LoginDTO;
import com.xuan.result.Result;
import com.xuan.security.session.SessionClient;
import com.xuan.security.session.SessionCredentials;
import com.xuan.service.auth.IAuthService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.auth.ISessionService;
import com.xuan.vo.auth.CaptchaVO;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证码和登录接口。
 */
@Slf4j
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SessionCredentials sessionCredentials;
    private final ICaptchaService captchaService;
    private final IAuthService authService;
    private final ISessionService sessionService;

    /**
     * 获取一次性验证码。
     *
     * @param type 验证码类型
     * @param request 当前请求
     * @return 图形验证码或数学题
     */
    @GetMapping("/captcha")
    @RateLimit(tokens = 30, burstCapacity = 30, timeWindow = 60)
    public Result<CaptchaVO> createCaptcha(@RequestParam @Pattern(regexp = "image|math") String type,
                                     HttpServletRequest request) {
        SessionClient client = sessionCredentials.loginClient(request);
        log.debug("获取验证码，终端={}，类型={}", client, type);
        return Result.ok(captchaService.createCaptcha(type, client));
    }

    /**
     * 发送注册或登录邮件验证码。
     *
     * @param emailCodeDTO 邮箱及用途
     * @param request 当前请求
     * @return 操作结果
     */
    @PostMapping("/email-codes")
    @RateLimit(tokens = 6, burstCapacity = 6, timeWindow = 60)
    public Result<Void> sendEmailCode(
            @Valid @RequestBody EmailCodeDTO emailCodeDTO,
            HttpServletRequest request) {
        SessionClient client = sessionCredentials.loginClient(request);
        captchaService.sendEmailCode(emailCodeDTO, client, request);
        log.info("发送邮件验证码成功，终端={}，用途={}", client, emailCodeDTO.getPurpose());
        return Result.ok(null);
    }

    /**
     * 使用用户名密码或邮箱验证码登录。
     *
     * @param loginDTO 登录凭据
     * @param request 当前请求
     * @param response 当前响应
     * @return 会话有效期和账号信息，手机另返回令牌
     */
    @PostMapping("/login")
    @RateLimit(tokens = 15, burstCapacity = 15, timeWindow = 60)
    public Result<SessionVO> login(
            @Valid @RequestBody LoginDTO loginDTO,
            HttpServletRequest request,
                                   HttpServletResponse response) {
        SessionClient client = sessionCredentials.loginClient(request);
        SessionVO session = authService.login(loginDTO, client, request, response);
        log.info("登录成功，终端={}，用户 ID={}", client, session.getAccount().getUser().getUserId());
        return Result.ok(session);
    }

    /**
     * 退出当前终端。
     *
     * @param response 当前响应
     * @return 操作结果
     */
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletResponse response) {
        long userId = StpUtil.getLoginIdAsLong();
        sessionService.logout(response);
        log.info("退出登录成功，用户 ID={}", userId);
        return Result.ok(null);
    }
}
