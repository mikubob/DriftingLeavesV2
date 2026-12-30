package xyz.xuan.controller.admin;

import xyz.xuan.service.FileRecordService;
import xyz.xuan.service.SocialLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 社交链接管理接口
 */
@RestController("adminSocialLinkController")
@RequestMapping("/admin/social-links")
@RequiredArgsConstructor
public class SocialLinkController {

    private final SocialLinkService socialLinkService;
    private final FileRecordService fileRecordService;
}
