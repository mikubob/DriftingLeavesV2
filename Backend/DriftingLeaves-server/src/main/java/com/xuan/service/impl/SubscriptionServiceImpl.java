package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Subscription;
import com.xuan.mapper.SubscriptionMapper;
import com.xuan.service.SubscriptionService;
import org.springframework.stereotype.Service;

/**
 * 邮件订阅服务实现
 */
@Service("subscriptionService")
public class SubscriptionServiceImpl extends ServiceImpl<SubscriptionMapper, Subscription> implements SubscriptionService {
}
