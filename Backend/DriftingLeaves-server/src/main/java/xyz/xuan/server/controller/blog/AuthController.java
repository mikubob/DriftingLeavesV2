package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.dto.blog.EmailCodeDTO;
import xyz.xuan.pojo.dto.blog.ResetPasswordDTO;
import xyz.xuan.pojo.dto.blog.UserRegisterDTO;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.vo.CaptchaVO;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.UserService;
import xyz.xuan.server.service.VerificationService;

/**
 * 博客注册、登录和找回密码接口
 */
@RestController("blogAuthController")
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final VerificationService verificationService;

    /**
     * 获取图形验证码
     *
     * @return 验证码标识和图片
     */
    @GetMapping("/captcha")
    @AccessLimit(seconds = 60, maxCount = 10)
    public ResponseResult<CaptchaVO> getCaptcha() {
        return ResponseResult.ok(verificationService.createCaptcha());
    }

    /**
     * 发送注册、找回密码或验证邮箱的验证码
     *
     * @param emailCodeDTO 目标邮箱、用途及图形验证码
     * @return 发送结果
     */
    @PostMapping("/email-codes")
    @AccessLimit(seconds = 60, maxCount = 1)
    public ResponseResult<Void> sendEmailCode(@Valid @RequestBody EmailCodeDTO emailCodeDTO) {
        verificationService.sendEmailCode(emailCodeDTO);
        return ResponseResult.ok();
    }

    /**
     * 使用邮箱注册博客账号
     *
     * @param userRegisterDTO 账号资料和邮箱验证码
     * @return 新用户 ID
     */
    @PostMapping("/register")
    public ResponseResult<Long> registerUser(@Valid @RequestBody UserRegisterDTO userRegisterDTO) {
        Long userId = userService.registerUser(userRegisterDTO);
        return ResponseResult.ok(userId);
    }

    /**
     * 通过已验证邮箱找回密码
     *
     * @param resetPasswordDTO 邮箱、验证码和新密码
     * @return 重置结果
     */
    @PostMapping("/reset-password")
    public ResponseResult<Void> resetPassword(@Valid @RequestBody ResetPasswordDTO resetPasswordDTO) {
        userService.resetPassword(resetPasswordDTO);
        return ResponseResult.ok();
    }

    /**
     * 使用用户名或已验证的邮箱登录博客
     *
     * @param passwordLoginDTO 登录账号和密码
     * @return 博客令牌及剩余有效时间
     */
    @PostMapping("/login")
    @AccessLimit(seconds = 60, maxCount = 10)
    public ResponseResult<LoginTokenVO> loginWithPassword(@Valid @RequestBody PasswordLoginDTO passwordLoginDTO) {
        LoginTokenVO loginToken = userService.loginWithPassword(passwordLoginDTO, LoginEntryEnum.BLOG);
        return ResponseResult.ok(loginToken);
    }

    /**
     * 注销当前博客会话
     *
     * @return 退出结果
     */
    @PostMapping("/logout")
    public ResponseResult<Void> logout() {
        StpUtil.logout();
        return ResponseResult.ok();
    }
}
