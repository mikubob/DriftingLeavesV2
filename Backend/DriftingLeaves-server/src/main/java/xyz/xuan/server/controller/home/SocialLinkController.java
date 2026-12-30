package xyz.xuan.server.controller.home;

import xyz.xuan.server.service.SocialLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 社交链接接口
 */
@RestController("homeSocialLinkController")
@RequestMapping("/social-links")
@RequiredArgsConstructor
public class SocialLinkController {

    private final SocialLinkService socialLinkService;
}
