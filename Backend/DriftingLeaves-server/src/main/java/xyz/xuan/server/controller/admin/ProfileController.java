package xyz.xuan.server.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.server.service.UserService;

/**
 * 后台当前账号与权限接口
 */
@RestController("adminProfileController")
@RequestMapping("/admin/me")
@RequiredArgsConstructor
public class ProfileController {

    private final UserService userService;
}
