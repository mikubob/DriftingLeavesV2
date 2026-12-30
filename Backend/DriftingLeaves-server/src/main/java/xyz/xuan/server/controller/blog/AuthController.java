package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.UserService;

/**
 * 博客登录与退出接口
 */
@RestController("blogAuthController")
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    /**
     * 使用用户名或已验证的邮箱登录博客
     *
     * @param passwordLoginDTO 登录账号和密码
     * @return 博客令牌及剩余有效时间
     */
    @PostMapping("/login")
    @AccessLimit(seconds = 60, maxCount = 10)
    public ResponseResult<LoginTokenVO> loginWithPassword(@Valid @RequestBody PasswordLoginDTO passwordLoginDTO) {
        LoginTokenVO loginToken = userService.loginWithPassword(passwordLoginDTO, StpUtil.getStpLogic());
        return ResponseResult.ok(loginToken);
    }

    /**
     * 退出博客，仅注销本次请求携带的令牌
     *
     * @return 退出结果
     */
    @PostMapping("/logout")
    public ResponseResult<Void> logout() {
        StpUtil.logout();
        return ResponseResult.ok();
    }
}
