package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.FriendLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 友情链接接口
 */
@RestController("blogFriendLinkController")
@RequestMapping("/blog/links")
@RequiredArgsConstructor
public class FriendLinkController {

    private final FriendLinkService friendLinkService;
}
