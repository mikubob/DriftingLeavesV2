package xyz.xuan.controller.admin;

import xyz.xuan.service.FileRecordService;
import xyz.xuan.service.FriendLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 友链管理接口
 */
@RestController
@RequestMapping("/admin/links")
@RequiredArgsConstructor
public class LinkController {

    private final FriendLinkService friendLinkService;
    private final FileRecordService fileRecordService;
}
