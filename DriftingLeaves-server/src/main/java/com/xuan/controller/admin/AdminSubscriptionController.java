package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.subscription.SubscriptionQueryDTO;
import com.xuan.dto.subscription.SubscriptionStatusDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.subscription.ISubscriptionService;
import com.xuan.vo.subscription.SubscriptionRowVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端邮件订阅接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/subscriptions")
@RequiredArgsConstructor
public class AdminSubscriptionController {

    private final ISubscriptionService subscriptionService;

    /**
     * 分页查询后台邮件订阅
     *
     * @param subscriptionQueryDTO 邮件订阅筛选条件和分页参数
     * @return 按订阅 ID 倒序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("blog:rss:query")
    public Result<IPage<SubscriptionRowVO>> pageSubscriptions(@Valid @ModelAttribute SubscriptionQueryDTO subscriptionQueryDTO) {
        log.debug("分页查询后台邮件订阅，页码={}，每页条数={}", subscriptionQueryDTO.getPage(), subscriptionQueryDTO.getPageSize());
        return Result.ok(subscriptionService.pageSubscriptions(subscriptionQueryDTO));
    }

    /**
     * 批量修改邮件订阅状态
     *
     * @param subscriptionStatusDTO 邮件订阅 ID 列表和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:rss:update")
    @OperationLog(value = OperationType.STATUS, target = "blog:rss", targetId = "#subscriptionStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateSubscriptionStatus(@Valid @RequestBody SubscriptionStatusDTO subscriptionStatusDTO) {
        subscriptionService.batchUpdateSubscriptionStatus(
                subscriptionStatusDTO.getIds(), subscriptionStatusDTO.getStatus());
        log.info("批量修改邮件订阅状态成功，数量={}，状态={}", subscriptionStatusDTO.getIds().size(), subscriptionStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 批量删除邮件订阅
     *
     * @param subscriptionIds 所选邮件订阅 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:rss:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:rss", targetId = "#subscriptionIds")
    public Result<Void> batchDeleteSubscriptions(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> subscriptionIds) {
        subscriptionService.batchDeleteSubscriptions(subscriptionIds);
        log.info("批量删除邮件订阅成功，数量={}", subscriptionIds.size());
        return Result.ok(null);
    }
}
