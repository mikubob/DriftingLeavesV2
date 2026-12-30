package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.FriendLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 友链管理接口
 */
@RestController("adminFriendLinkController")
@RequestMapping("/admin/links")
@RequiredArgsConstructor
public class FriendLinkController {

    private final FriendLinkService friendLinkService;
    private final FileRecordService fileRecordService;
}
