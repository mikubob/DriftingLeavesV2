package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.OwnerProfileService;
import xyz.xuan.server.service.SiteSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站点设置与站长资料接口
 */
@RestController("adminSiteController")
@RequestMapping("/admin/site")
@RequiredArgsConstructor
public class SiteController {

    private final SiteSettingService siteSettingService;
    private final OwnerProfileService ownerProfileService;
    private final FileRecordService fileRecordService;
}
