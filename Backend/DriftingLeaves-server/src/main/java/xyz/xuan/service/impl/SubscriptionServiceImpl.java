package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Subscription;
import xyz.xuan.mapper.SubscriptionMapper;
import xyz.xuan.service.SubscriptionService;
import org.springframework.stereotype.Service;

/**
 * 邮件订阅服务实现
 */
@Service("subscriptionService")
public class SubscriptionServiceImpl extends ServiceImpl<SubscriptionMapper, Subscription> implements SubscriptionService {
}
