package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.SubscriptionQueryDTO;
import xyz.xuan.pojo.dto.blog.SubscriptionPreferencesDTO;
import xyz.xuan.pojo.entity.Subscription;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.enums.StatusEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.SubscriptionVO;
import xyz.xuan.pojo.vo.admin.SubscriptionDetailVO;
import xyz.xuan.pojo.vo.admin.SubscriptionListVO;
import xyz.xuan.server.mapper.SubscriptionMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.service.SubscriptionService;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 邮件订阅服务实现
 */
@Service("subscriptionService")
@RequiredArgsConstructor
public class SubscriptionServiceImpl extends ServiceImpl<SubscriptionMapper, Subscription> implements SubscriptionService {

    private final SubscriptionMapper subscriptionMapper;
    private final UserMapper userMapper;
    private final Clock clock;

    /**
     * 按当前登录账号读取偏好和投递状态
     *
     * @return 本人订阅，无记录时为空
     */
    @Override
    public SubscriptionVO getCurrentUserSubscription() {
        User user = getCurrentUser();
        Subscription subscription = getById(user.getId());
        if (subscription == null) {
            return null;
        }
        return BeanUtil.copyProperties(subscription, SubscriptionVO.class);
    }

    /**
     * 核对当前邮箱并按用户 ID 创建唯一的订阅记录
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @return 订阅用户 ID
     * @throws BusinessException 邮箱未验证或已有订阅记录
     */
    @Override
    public Long addSubscription(SubscriptionPreferencesDTO subscriptionPreferencesDTO) {
        User user = getCurrentUser();
        checkVerifiedEmail(user);

        Subscription subscription = BeanUtil.copyProperties(subscriptionPreferencesDTO, Subscription.class);
        subscription.setUserId(user.getId());
        subscription.setIsSubscribed(YesNoEnum.YES.getCode());
        subscription.setIsDisabled(YesNoEnum.NO.getCode());
        subscription.setSubscribeTime(LocalDateTime.now(clock));
        try {
            subscriptionMapper.insert(subscription);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, "已有订阅记录");
        }
        return user.getId();
    }

    /**
     * 仅更新已订阅用户的三项通知偏好
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @throws BusinessException 当前未订阅
     */
    @Override
    public void updateSubscriptionPreferences(SubscriptionPreferencesDTO subscriptionPreferencesDTO) {
        User user = getCurrentUser();
        Subscription preferences = BeanUtil.copyProperties(subscriptionPreferencesDTO, Subscription.class);
        boolean updated = lambdaUpdate()
                .eq(Subscription::getUserId, user.getId())
                .eq(Subscription::getIsSubscribed, YesNoEnum.YES.getCode())
                .update(preferences);
        if (!updated) {
            throw new BusinessException(409, "当前未订阅");
        }
    }

    /**
     * 仅在订阅状态改变时记录对应时间，保留偏好和后台暂停状态
     *
     * @param isSubscribed 1 恢复订阅，0 退订
     * @throws BusinessException 订阅不存在或恢复时邮箱未验证
     */
    @Override
    public void updateSubscriptionStatus(Integer isSubscribed) {
        User user = getCurrentUser();
        Subscription subscription = getById(user.getId());
        if (subscription == null) {
            throw new BusinessException(404, MessageConstants.SUBSCRIPTION_NOT_FOUND);
        }
        if (isSubscribed.equals(subscription.getIsSubscribed())) {
            return;
        }

        Subscription changes = new Subscription();
        changes.setIsSubscribed(isSubscribed);
        if (isSubscribed == YesNoEnum.YES.getCode()) {
            checkVerifiedEmail(user);
            changes.setSubscribeTime(LocalDateTime.now(clock));
        } else {
            changes.setUnsubscribeTime(LocalDateTime.now(clock));
        }

        boolean updated = lambdaUpdate()
                .eq(Subscription::getUserId, user.getId())
                .eq(Subscription::getIsSubscribed, subscription.getIsSubscribed())
                .update(changes);
        if (!updated) {
            throw new BusinessException(409, "订阅状态已变化");
        }
    }

    /**
     * 按最近订阅时间和用户 ID 倒序查询订阅记录
     *
     * @param subscriptionQueryDTO 分页和筛选条件
     * @return 订阅分页结果
     */
    @Override
    public PageResult<SubscriptionListVO> getSubscriptionPage(SubscriptionQueryDTO subscriptionQueryDTO) {
        Page<SubscriptionListVO> page = new Page<>(subscriptionQueryDTO.getPageNum(), subscriptionQueryDTO.getPageSize());
        Page<SubscriptionListVO> subscriptions = subscriptionMapper.selectSubscriptionPage(page, subscriptionQueryDTO);
        return PageResult.from(subscriptions);
    }

    /**
     * 查询指定用户的订阅信息和当前邮箱
     *
     * @param userId 订阅用户 ID
     * @return 订阅详情
     * @throws BusinessException 订阅不存在
     */
    @Override
    public SubscriptionDetailVO getSubscriptionDetail(Long userId) {
        SubscriptionDetailVO subscription = subscriptionMapper.selectSubscriptionDetail(userId);
        if (subscription == null) {
            throw new BusinessException(404, MessageConstants.SUBSCRIPTION_NOT_FOUND);
        }
        return subscription;
    }

    /**
     * 只更新管理员设置的投递暂停标记
     *
     * @param userId     订阅用户 ID
     * @param isDisabled 1 暂停，0 恢复
     * @throws BusinessException 订阅不存在
     */
    @Override
    public void updateSubscriptionDelivery(Long userId, Integer isDisabled) {
        boolean updated = lambdaUpdate()
                .eq(Subscription::getUserId, userId)
                .set(Subscription::getIsDisabled, isDisabled)
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.SUBSCRIPTION_NOT_FOUND);
        }
    }

    /**
     * 删除指定用户的订阅和偏好，保留用户账号
     *
     * @param userId 订阅用户 ID
     */
    @Override
    public void deleteSubscription(Long userId) {
        subscriptionMapper.deleteById(userId);
    }

    /**
     * 查询博客会话对应的启用账号
     *
     * @return 用户标识和当前邮箱资料
     * @throws BusinessException 账号已删除或停用
     */
    private User getCurrentUser() {
        Long userId = StpUtil.getLoginIdAsLong();
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .select(User::getId, User::getEmail, User::getEmailVerifiedTime)
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode()));
        if (user == null) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        return user;
    }

    /**
     * 首次订阅和恢复订阅时检查当前邮箱
     *
     * @param user 当前账号
     * @throws BusinessException 邮箱未绑定或未验证
     */
    private void checkVerifiedEmail(User user) {
        if (StrUtil.isBlank(user.getEmail()) || user.getEmailVerifiedTime() == null) {
            throw new BusinessException(409, "请先验证邮箱");
        }
    }
}
