package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人订阅接口
 */
@RestController("blogSubscriptionController")
@RequestMapping("/me/subscription")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
}
