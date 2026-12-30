package xyz.xuan.server.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.server.service.UserService;

/**
 * 后台登录与退出接口
 */
@RestController("adminAuthController")
@RequestMapping("/admin/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
}
