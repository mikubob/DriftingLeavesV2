package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.SubscriptionQueryDTO;
import xyz.xuan.pojo.dto.blog.SubscriptionPreferencesDTO;
import xyz.xuan.pojo.entity.Subscription;
import xyz.xuan.pojo.vo.SubscriptionVO;
import xyz.xuan.pojo.vo.admin.SubscriptionDetailVO;
import xyz.xuan.pojo.vo.admin.SubscriptionListVO;

/**
 * 邮件订阅服务
 */
public interface SubscriptionService extends IService<Subscription> {

    /**
     * 查询本人订阅
     *
     * @return 本人订阅，无记录时为空
     */
    SubscriptionVO getCurrentUserSubscription();

    /**
     * 首次订阅邮件通知
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @return 订阅用户 ID
     * @throws BusinessException 邮箱未验证或已有订阅记录
     */
    Long addSubscription(SubscriptionPreferencesDTO subscriptionPreferencesDTO);

    /**
     * 修改本人通知偏好
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @throws BusinessException 当前未订阅
     */
    void updateSubscriptionPreferences(SubscriptionPreferencesDTO subscriptionPreferencesDTO);

    /**
     * 退订或恢复本人订阅
     *
     * @param isSubscribed 1 恢复订阅，0 退订
     * @throws BusinessException 订阅不存在或恢复时邮箱未验证
     */
    void updateSubscriptionStatus(Integer isSubscribed);

    /**
     * 分页查询订阅记录
     *
     * @param subscriptionQueryDTO 分页和筛选条件
     * @return 订阅分页结果
     */
    PageResult<SubscriptionListVO> getSubscriptionPage(SubscriptionQueryDTO subscriptionQueryDTO);

    /**
     * 查询订阅详情
     *
     * @param userId 订阅用户 ID
     * @return 订阅详情
     * @throws BusinessException 订阅不存在
     */
    SubscriptionDetailVO getSubscriptionDetail(Long userId);

    /**
     * 暂停或恢复邮件投递
     *
     * @param userId     订阅用户 ID
     * @param isDisabled 1 暂停，0 恢复
     * @throws BusinessException 订阅不存在
     */
    void updateSubscriptionDelivery(Long userId, Integer isDisabled);

    /**
     * 删除订阅记录
     *
     * @param userId 订阅用户 ID
     */
    void deleteSubscription(Long userId);
}
