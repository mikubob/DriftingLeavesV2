package com.xuan.mapper.subscription;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.subscription.BlogRssSubscription;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 邮件订阅 Mapper，账号换绑时终止旧地址的订阅。
 */
@Mapper
public interface SubscriptionMapper extends BaseMapper<BlogRssSubscription> {

    /**
     * 核对启用账号的已验证申请。
     *
     * @param subscriptionIds 所选订阅 ID
     * @return 仍可激活的条数
     */
    int countEligibleSubscriptions(@Param("subscriptionIds") List<Long> subscriptionIds);

    /**
     * 查找提交后仍能接收新文章的地址。
     *
     * @return 有效订阅的邮箱
     */
    List<String> selectRecipientEmails();

    /**
     * 核对父留言作者的订阅，换绑、停用或退订后不再投递。
     *
     * @param userId 父留言作者 ID
     * @return 已确认的有效邮箱，无匹配时为空
     */
    String selectReplyRecipient(@Param("userId") Long userId);
}
