package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.site.AdminLinkDTO;
import com.xuan.dto.site.LinkQueryDTO;
import com.xuan.dto.site.LinkStatusDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.IFriendLinkService;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.AdminLinkVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端友链接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/links")
@RequiredArgsConstructor
public class AdminLinkController {

    private final IFriendLinkService friendLinkService;

    /**
     * 查询后台友链。
     *
     * @param linkQueryDTO 友链筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("blog:link:query")
    public Result<Page<AdminLinkVO>> pageFriendLinks(@Valid @ModelAttribute LinkQueryDTO linkQueryDTO) {
        log.debug("分页查询后台友链，页码={}，每页条数={}", linkQueryDTO.getPage(), linkQueryDTO.getPageSize());
        return Result.ok(friendLinkService.pageFriendLinks(linkQueryDTO));
    }

    /**
     * 新增友链。
     *
     * @param adminLinkDTO 友链表单
     * @return 含新 ID 的友链
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:link:create")
    @OperationLog(value = OperationType.CREATE, target = "blog:link", targetId = "#result.data.linkId",
            fieldsKey = "form", fields = {"status", "sortOrder", "applicantId"})
    public Result<AdminLinkVO> addFriendLink(@Valid @RequestBody AdminLinkDTO adminLinkDTO) {
        AdminLinkVO result = friendLinkService.addFriendLink(adminLinkDTO);
        log.info("新增友链成功，友链 ID={}", result.getLinkId());
        return Result.ok(result);
    }

    /**
     * 编辑友链，省略申请人时保留绑定。
     *
     * @param linkId 友链 ID
     * @param adminLinkDTO 友链表单
     * @return 编辑后的友链
     */
    @PutMapping("/{linkId}")
    @SaCheckPermission("blog:link:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:link", targetId = "#linkId",
            fieldsKey = "form", fields = {"status", "sortOrder", "applicantId"})
    public Result<AdminLinkVO> updateFriendLink(
            @PathVariable Long linkId,
            @Valid @RequestBody AdminLinkDTO adminLinkDTO) {
        AdminLinkVO result = friendLinkService.updateFriendLink(linkId, adminLinkDTO);
        log.info("编辑友链成功，友链 ID={}", linkId);
        return Result.ok(result);
    }

    /**
     * 批量修改友链状态。
     *
     * @param friendLinkStatusDTO 所选记录和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:link:update")
    @OperationLog(value = OperationType.STATUS, target = "blog:link", targetId = "#friendLinkStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateFriendLinkStatus(@Valid @RequestBody LinkStatusDTO friendLinkStatusDTO) {
        friendLinkService.batchUpdateFriendLinkStatus(friendLinkStatusDTO.getIds(), friendLinkStatusDTO.getStatus());
        log.info("批量修改友链状态成功，数量={}，状态={}", friendLinkStatusDTO.getIds().size(), friendLinkStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 查询友链完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    @GetMapping("/order")
    @SaCheckPermission({"blog:link:query", "blog:link:update"})
    public Result<List<OrderItemVO>> getFriendLinkOrder() {
        log.debug("查询友链完整顺序");
        return Result.ok(friendLinkService.getFriendLinkOrder());
    }

    /**
     * 保存友链完整顺序。
     *
     * @param friendLinkOrderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("blog:link:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "blog:link", targetId = "#friendLinkOrderDTO.ids")
    public Result<Void> updateFriendLinkOrder(@Valid @RequestBody IdListDTO friendLinkOrderDTO) {
        friendLinkService.updateFriendLinkOrder(friendLinkOrderDTO.getIds());
        log.info("保存友链排序成功，数量={}", friendLinkOrderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除友链。
     *
     * @param linkIds 所选友链 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:link:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:link", targetId = "#linkIds")
    public Result<Void> batchDeleteFriendLinks(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> linkIds) {
        friendLinkService.batchDeleteFriendLinks(linkIds);
        log.info("批量删除友链成功，数量={}", linkIds.size());
        return Result.ok(null);
    }
}
