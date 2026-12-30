package com.xuan.controller.admin;

import com.xuan.service.FriendLinkGroupService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 友链分组管理接口
 */
@RestController
@RequestMapping("/admin/link-groups")
@RequiredArgsConstructor
public class LinkGroupController {

    private final FriendLinkGroupService friendLinkGroupService;
}
