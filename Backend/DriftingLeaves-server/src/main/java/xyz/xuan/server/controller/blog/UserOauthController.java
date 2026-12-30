package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.UserOauthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 第三方登录接口
 */
@RestController
@RequestMapping("/auth/oauth")
@RequiredArgsConstructor
public class UserOauthController {

    private final UserOauthService userOauthService;
}
