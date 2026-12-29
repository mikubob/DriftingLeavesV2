package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.PageViewQueryDTO;
import com.xuan.dto.VisitorBlockDTO;
import com.xuan.dto.VisitorQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.stats.IVisitorService;
import com.xuan.vo.stats.ViewVO;
import com.xuan.vo.stats.VisitorVO;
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
 * 管理端访客、封禁和浏览明细接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminVisitorController {

    private final IVisitorService visitorService;

    /**
     * 分页查询访客。
     *
     * @param visitorQueryDTO 访客筛选条件和分页参数
     * @return 访客分页结果
     */
    @GetMapping("/visitors")
    @SaCheckPermission("blog:visitor:query")
    public Result<Page<VisitorVO>> pageVisitors(
            @Valid @ModelAttribute VisitorQueryDTO visitorQueryDTO) {
        log.debug("查询访客，页码={}，每页条数={}", visitorQueryDTO.getPage(), visitorQueryDTO.getPageSize());
        return Result.ok(visitorService.pageVisitors(visitorQueryDTO));
    }

    /**
     * 批量封禁或解封访客。
     *
     * @param visitorBlockDTO 所选访客、目标状态和封禁期限
     * @return 操作结果
     */
    @PutMapping("/visitors/block")
    @OperationLog(value = OperationType.STATUS, target = "blog:visitor", targetId = "#visitorBlockDTO.ids",
            fieldsKey = "visitorBlockDTO", fields = {"isBlocked"})
    public Result<Void> batchBlockVisitors(@Valid @RequestBody VisitorBlockDTO visitorBlockDTO) {
        visitorService.batchBlockVisitors(visitorBlockDTO);
        log.info("修改访客封禁成功，数量={}，状态={}", visitorBlockDTO.getIds().size(), visitorBlockDTO.getIsBlocked());
        return Result.ok(null);
    }

    /**
     * 批量删除访客。
     *
     * @param visitorIds 所选访客 ID 列表
     * @return 操作结果
     */
    @DeleteMapping("/visitors")
    @SaCheckPermission("blog:visitor:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:visitor", targetId = "#visitorIds")
    public Result<Void> batchDeleteVisitors(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> visitorIds) {
        visitorService.batchDeleteVisitors(visitorIds);
        log.info("删除访客成功，数量={}", visitorIds.size());
        return Result.ok(null);
    }

    /**
     * 分页查询浏览明细。
     *
     * @param pageViewQueryDTO 浏览明细筛选条件和分页参数
     * @return 浏览明细分页结果
     */
    @GetMapping("/page-views")
    @SaCheckPermission("blog:view:query")
    public Result<IPage<ViewVO>> pageViews(
            @Valid @ModelAttribute PageViewQueryDTO pageViewQueryDTO) {
        log.debug("查询浏览明细，页码={}，每页条数={}", pageViewQueryDTO.getPage(), pageViewQueryDTO.getPageSize());
        return Result.ok(visitorService.pageViews(pageViewQueryDTO));
    }

    /**
     * 批量删除浏览明细。
     *
     * @param pageViewIds 所选浏览明细 ID 列表
     * @return 操作结果
     */
    @DeleteMapping("/page-views")
    @SaCheckPermission("blog:view:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:view", targetId = "#pageViewIds")
    public Result<Void> batchDeletePageViews(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> pageViewIds) {
        visitorService.batchDeletePageViews(pageViewIds);
        log.info("删除浏览明细成功，数量={}", pageViewIds.size());
        return Result.ok(null);
    }
}
