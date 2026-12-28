package com.xuan.service.subscription.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.subscription.SubscriptionQueryDTO;
import com.xuan.entity.subscription.BlogRssSubscription;
import com.xuan.mapper.subscription.SubscriptionMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.subscription.ISubscriptionService;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.subscription.SubscriptionRowVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 管理已提交的订阅申请，确认时间只由用户验证流程写入。
 */
@Service
@RequiredArgsConstructor
public class SubscriptionServiceImpl implements ISubscriptionService {

    private final SubscriptionMapper subscriptionMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final Clock databaseClock;

    /**
     * 邮箱沿用账号归一化规则，按字面包含匹配。
     *
     * @param subscriptionQueryDTO 查询条件
     * @return 按订阅 ID 倒序的当前页
     */
    @Override
    public IPage<SubscriptionRowVO> pageSubscriptions(SubscriptionQueryDTO subscriptionQueryDTO) {
        // 1. 核对全站权限，再按账号邮箱的规则处理搜索词。
        saTokenAuthorization.requireAdminAll("blog:rss:query");
        String email = subscriptionQueryDTO.getEmail() == null
                ? null : subscriptionQueryDTO.getEmail().strip().toLowerCase(Locale.ROOT);
        if (email != null && email.isEmpty()) {
            throw new IllegalArgumentException("请输入邮箱关键词");
        }

        // 2. 邮箱按字面匹配，查询单条订阅时也沿用分页结构。
        Long subscriptionId = subscriptionQueryDTO.getId();
        Long userId = subscriptionQueryDTO.getUserId();
        Integer status = subscriptionQueryDTO.getStatus();
        Page<BlogRssSubscription> page = subscriptionMapper.selectPage(
                new Page<>(subscriptionQueryDTO.getPage(), subscriptionQueryDTO.getPageSize()),
                new LambdaQueryWrapper<BlogRssSubscription>()
                    .eq(subscriptionId != null, BlogRssSubscription::getSubscriptionId, subscriptionId)
                    .eq(userId != null, BlogRssSubscription::getUserId, userId)
                    .eq(status != null, BlogRssSubscription::getStatus, status)
                    .like(email != null, BlogRssSubscription::getEmail, LikeUtil.escape(email))
                    .orderByDesc(BlogRssSubscription::getSubscriptionId));
        return page.convert(subscription -> BeanUtil.copyProperties(subscription, SubscriptionRowVO.class));
    }

    /**
     * 激活前后核对账号，唯一索引负责拦截并发占用同一邮箱。
     *
     * @param subscriptionIds 订阅 ID 列表
     * @param status 1 激活，2 退订
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSubscriptionStatus(List<Long> subscriptionIds, Integer status) {
        // 1. 退订也要保留已验证时间，未验证的申请不能借退订再激活。
        saTokenAuthorization.requireAdminAll("blog:rss:update");
        requireSubscriptions(subscriptionIds);
        boolean activate = status == 1;
        if (activate && subscriptionMapper.countEligibleSubscriptions(subscriptionIds) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请核对账号、邮箱和验证状态");
        }

        // 2. 原值重试不改时间。换绑并发清除了验证时间时不能重新激活。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        subscriptionMapper.update(new BlogRssSubscription(), new LambdaUpdateWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)
                .ne(BlogRssSubscription::getStatus, status)
                .isNotNull(activate, BlogRssSubscription::getVerifiedAt)
                .set(BlogRssSubscription::getStatus, status)
                .set(activate, BlogRssSubscription::getSubscribeTime, now)
                .set(BlogRssSubscription::getUnsubscribeTime, activate ? null : now));

        // 3. 重查整批，缺项或申请已失效时回滚其他记录。
        requireSubscriptions(subscriptionIds);
        if (subscriptionMapper.selectCount(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)
                .eq(BlogRssSubscription::getStatus, status)) != subscriptionIds.size()
                || activate && subscriptionMapper.countEligibleSubscriptions(subscriptionIds) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "订阅状态已变化");
        }
    }

    /**
     * 按实际删除数量判断整批结果。
     *
     * @param subscriptionIds 订阅 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteSubscriptions(List<Long> subscriptionIds) {
        // 1. 删除前确认整批订阅都存在。
        saTokenAuthorization.requireAdminAll("blog:rss:delete");
        requireSubscriptions(subscriptionIds);

        // 2. 并发删除导致数量不足时，回滚本次已删除的记录。
        if (subscriptionMapper.deleteByIds(subscriptionIds) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订阅不存在");
        }
    }

    /**
     * 拒绝不完整的目标集合。
     *
     * @param subscriptionIds 订阅 ID 列表
     */
    private void requireSubscriptions(List<Long> subscriptionIds) {
        if (subscriptionIds.isEmpty() || subscriptionMapper.selectCount(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getSubscriptionId, subscriptionIds)) != subscriptionIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订阅不存在");
        }
    }
}
