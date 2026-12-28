package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.stats.PageViewQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.stats.IPageViewService;
import com.xuan.vo.stats.ViewVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端浏览明细接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/page-views")
@RequiredArgsConstructor
public class AdminPageViewController {

    private final IPageViewService pageViewService;

    /**
     * 分页查询浏览明细。
     *
     * @param pageViewQueryDTO 浏览明细筛选条件和分页参数
     * @return 浏览明细分页结果
     */
    @GetMapping
    @SaCheckPermission("blog:view:query")
    public Result<IPage<ViewVO>> pageViews(
            @Valid @ModelAttribute PageViewQueryDTO pageViewQueryDTO) {
        log.debug("查询浏览明细，页码={}，每页条数={}", pageViewQueryDTO.getPage(), pageViewQueryDTO.getPageSize());
        return Result.ok(pageViewService.pageViews(pageViewQueryDTO));
    }

    /**
     * 批量删除浏览明细。
     *
     * @param pageViewIds 所选浏览明细 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:view:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:view", targetId = "#pageViewIds")
    public Result<Void> batchDeletePageViews(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> pageViewIds) {
        pageViewService.batchDeletePageViews(pageViewIds);
        log.info("删除浏览明细成功，数量={}", pageViewIds.size());
        return Result.ok(null);
    }
}
