package xyz.xuan.server.controller.blog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.blog.SubscriptionPreferencesDTO;
import xyz.xuan.pojo.dto.blog.SubscriptionStatusDTO;
import xyz.xuan.pojo.vo.SubscriptionVO;
import xyz.xuan.server.service.SubscriptionService;

/**
 * 个人订阅接口
 */
@RestController("blogSubscriptionController")
@RequestMapping("/me/subscription")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    /**
     * 查询本人订阅
     *
     * @return 本人订阅，无记录时为空
     */
    @GetMapping
    public ResponseResult<SubscriptionVO> getCurrentUserSubscription() {
        return ResponseResult.ok(subscriptionService.getCurrentUserSubscription());
    }

    /**
     * 首次订阅邮件通知
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @return 订阅用户 ID
     */
    @PostMapping
    public ResponseResult<Long> addSubscription(
            @Valid @RequestBody SubscriptionPreferencesDTO subscriptionPreferencesDTO) {
        return ResponseResult.ok(subscriptionService.addSubscription(subscriptionPreferencesDTO));
    }

    /**
     * 修改本人通知偏好
     *
     * @param subscriptionPreferencesDTO 通知偏好
     * @return 修改结果
     */
    @PutMapping("/preferences")
    public ResponseResult<Void> updateSubscriptionPreferences(
            @Valid @RequestBody SubscriptionPreferencesDTO subscriptionPreferencesDTO) {
        subscriptionService.updateSubscriptionPreferences(subscriptionPreferencesDTO);
        return ResponseResult.ok();
    }

    /**
     * 退订或恢复本人订阅
     *
     * @param subscriptionStatusDTO 1 恢复订阅，0 退订
     * @return 操作结果
     */
    @PutMapping("/status")
    public ResponseResult<Void> updateSubscriptionStatus(
            @Valid @RequestBody SubscriptionStatusDTO subscriptionStatusDTO) {
        subscriptionService.updateSubscriptionStatus(subscriptionStatusDTO.getIsSubscribed());
        return ResponseResult.ok();
    }
}
