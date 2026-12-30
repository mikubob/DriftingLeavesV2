package com.xuan.controller.admin;

import com.xuan.service.FileRecordService;
import com.xuan.service.OwnerProfileService;
import com.xuan.service.SiteSettingService;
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
