package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理接口
 */
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserRoleService userRoleService;
    private final FileRecordService fileRecordService;
}
