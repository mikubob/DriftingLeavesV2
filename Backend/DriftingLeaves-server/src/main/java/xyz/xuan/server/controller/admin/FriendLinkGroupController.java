package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.FriendLinkGroupService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 友链分组管理接口
 */
@RestController
@RequestMapping("/admin/link-groups")
@RequiredArgsConstructor
public class FriendLinkGroupController {

    private final FriendLinkGroupService friendLinkGroupService;
}
