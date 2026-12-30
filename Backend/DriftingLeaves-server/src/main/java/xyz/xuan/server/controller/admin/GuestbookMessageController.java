package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.GuestbookMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 留言管理接口
 */
@RestController("adminGuestbookMessageController")
@RequestMapping("/admin/messages")
@RequiredArgsConstructor
public class GuestbookMessageController {

    private final GuestbookMessageService guestbookMessageService;
}
