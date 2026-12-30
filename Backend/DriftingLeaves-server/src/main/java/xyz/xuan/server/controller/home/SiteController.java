package xyz.xuan.server.controller.home;

import xyz.xuan.server.service.OwnerProfileService;
import xyz.xuan.server.service.SiteSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网站与站长资料接口
 */
@RestController("homeSiteController")
@RequestMapping("/site")
@RequiredArgsConstructor
public class SiteController {

    private final SiteSettingService siteSettingService;
    private final OwnerProfileService ownerProfileService;
}
