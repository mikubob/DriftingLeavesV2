package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.UserService;

/**
 * 后台登录与退出接口
 */
@RestController("adminAuthController")
@RequestMapping("/admin/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    /**
     * 使用用户名或已验证的邮箱登录后台
     *
     * @param passwordLoginDTO 登录账号和密码
     * @return 后台令牌及剩余有效时间
     */
    @PostMapping("/login")
    @AccessLimit(seconds = 60, maxCount = 10)
    public ResponseResult<LoginTokenVO> loginWithPassword(@Valid @RequestBody PasswordLoginDTO passwordLoginDTO) {
        LoginTokenVO loginToken = userService.loginWithPassword(passwordLoginDTO, LoginEntryEnum.ADMIN);
        return ResponseResult.ok(loginToken);
    }

    /**
     * 注销当前后台会话
     *
     * @return 退出结果
     */
    @PostMapping("/logout")
    public ResponseResult<Void> logout() {
        SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).logout();
        return ResponseResult.ok();
    }
}
