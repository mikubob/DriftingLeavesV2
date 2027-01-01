package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.SubscriptionDeliveryDTO;
import xyz.xuan.pojo.dto.admin.SubscriptionQueryDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.SubscriptionDetailVO;
import xyz.xuan.pojo.vo.admin.SubscriptionListVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.SubscriptionService;

/**
 * 订阅管理接口
 */
@RestController("adminSubscriptionController")
@RequestMapping("/admin/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    /**
     * 分页查询订阅记录
     *
     * @param subscriptionQueryDTO 分页和筛选条件
     * @return 订阅分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:subscription:list")
    public ResponseResult<PageResult<SubscriptionListVO>> getSubscriptionPage(
            @Valid SubscriptionQueryDTO subscriptionQueryDTO) {
        return ResponseResult.ok(subscriptionService.getSubscriptionPage(subscriptionQueryDTO));
    }

    /**
     * 查询订阅详情
     *
     * @param userId 订阅用户 ID
     * @return 订阅详情
     */
    @GetMapping("/{userId}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:subscription:details")
    public ResponseResult<SubscriptionDetailVO> getSubscriptionDetail(@PathVariable @Positive Long userId) {
        return ResponseResult.ok(subscriptionService.getSubscriptionDetail(userId));
    }

    /**
     * 暂停或恢复邮件投递
     *
     * @param userId                  订阅用户 ID
     * @param subscriptionDeliveryDTO 1 暂停，0 恢复
     * @return 操作结果
     */
    @PutMapping("/{userId}/status")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:subscription:status:update")
    @LogOperation(action = OperationType.STATUS, targetType = "邮件订阅", targetId = "#userId")
    public ResponseResult<Void> updateSubscriptionDelivery(
            @PathVariable @Positive Long userId,
            @Valid @RequestBody SubscriptionDeliveryDTO subscriptionDeliveryDTO) {
        subscriptionService.updateSubscriptionDelivery(userId, subscriptionDeliveryDTO.getIsDisabled());
        return ResponseResult.ok();
    }

    /**
     * 删除订阅记录
     *
     * @param userId 订阅用户 ID
     * @return 删除结果
     */
    @DeleteMapping("/{userId}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:subscription:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "邮件订阅", targetId = "#userId")
    public ResponseResult<Void> deleteSubscription(@PathVariable @Positive Long userId) {
        subscriptionService.deleteSubscription(userId);
        return ResponseResult.ok();
    }
}
