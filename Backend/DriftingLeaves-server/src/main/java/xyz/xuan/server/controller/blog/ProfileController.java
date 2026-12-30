package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心接口
 */
@RestController("blogProfileController")
@RequestMapping("/me")
@RequiredArgsConstructor
public class ProfileController {

    private final UserService userService;
    private final UserOauthService userOauthService;
    private final FileRecordService fileRecordService;
}
