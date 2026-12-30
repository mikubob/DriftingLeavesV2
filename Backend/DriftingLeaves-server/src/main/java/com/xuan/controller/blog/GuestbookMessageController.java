package com.xuan.controller.blog;

import com.xuan.service.GuestbookMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 留言板接口
 */
@RestController
@RequestMapping("/blog/messages")
@RequiredArgsConstructor
public class GuestbookMessageController {

    private final GuestbookMessageService guestbookMessageService;
}
