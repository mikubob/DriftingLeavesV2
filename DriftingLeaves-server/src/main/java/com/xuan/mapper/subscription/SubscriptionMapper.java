package com.xuan.mapper.subscription;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.subscription.BlogRssSubscription;
import org.apache.ibatis.annotations.Mapper;

/**
 * 邮件订阅 Mapper，账号换绑时终止旧地址的订阅。
 */
@Mapper
public interface SubscriptionMapper extends BaseMapper<BlogRssSubscription> {
}
