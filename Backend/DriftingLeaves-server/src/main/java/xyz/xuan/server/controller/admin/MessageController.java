package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.GuestbookMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 留言管理接口
 */
@RestController
@RequestMapping("/admin/messages")
@RequiredArgsConstructor
public class MessageController {

    private final GuestbookMessageService guestbookMessageService;
}
