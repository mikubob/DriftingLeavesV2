package com.xuan.controller.blog;

import com.xuan.service.FileRecordService;
import com.xuan.service.UserOauthService;
import com.xuan.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心接口
 */
@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class ProfileController {

    private final UserService userService;
    private final UserOauthService userOauthService;
    private final FileRecordService fileRecordService;
}
