package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订阅管理接口
 */
@RestController("adminSubscriptionController")
@RequestMapping("/admin/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
}
