package com.xuan.controller.home;

import com.xuan.service.OwnerProfileService;
import com.xuan.service.SiteSettingService;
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
