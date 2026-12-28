package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.site.ExperienceDTO;
import com.xuan.dto.site.ExperienceQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.IExperienceService;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.ExperienceVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.UniqueElements;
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
 * 管理端简历经历接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/experiences")
@RequiredArgsConstructor
public class AdminExperienceController {

    private final IExperienceService experienceService;

    /**
     * 查询后台简历经历。
     *
     * @param queryDTO 简历经历筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("cv:experience:query")
    public Result<Page<ExperienceVO>> list(@Valid @ModelAttribute ExperienceQueryDTO queryDTO) {
        return Result.ok(experienceService.list(queryDTO));
    }

    /**
     * 新增简历经历。
     *
     * @param form 简历经历表单
     * @return 含新 ID 的简历经历
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("cv:experience:create")
    @OperationLog(value = OperationType.CREATE, target = "cv:experience", targetId = "#result.data.experienceId",
            fields = {"status", "sortOrder"})
    public Result<ExperienceVO> create(@Valid @RequestBody ExperienceDTO form) {
        ExperienceVO result = experienceService.create(form);
        log.info("新增简历经历成功，简历经历 ID={}", result.getExperienceId());
        return Result.ok(result);
    }

    /**
     * 编辑简历经历。
     *
     * @param experienceId 简历经历 ID
     * @param form 简历经历表单
     * @return 编辑后的简历经历
     */
    @PutMapping("/{experienceId}")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.UPDATE, target = "cv:experience", targetId = "#experienceId",
            fields = {"status", "sortOrder"})
    public Result<ExperienceVO> update(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String experienceId,
            @Valid @RequestBody ExperienceDTO form) {
        ExperienceVO result = experienceService.update(Long.valueOf(experienceId), form);
        log.info("编辑简历经历成功，简历经历 ID={}", experienceId);
        return Result.ok(result);
    }

    /**
     * 批量修改简历经历状态。
     *
     * @param statusDTO 所选记录和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.STATUS, target = "cv:experience", targetId = "#statusDTO.ids",
            fields = {"status"})
    public Result<Void> changeStatus(@Valid @RequestBody BinaryStatusDTO statusDTO) {
        experienceService.changeStatus(statusDTO.getIds(), statusDTO.getStatus());
        log.info("批量修改简历经历状态成功，数量={}，状态={}", statusDTO.getIds().size(), statusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 查询简历经历完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    @GetMapping("/order")
    @SaCheckPermission({"cv:experience:query", "cv:experience:update"})
    public Result<List<OrderItemVO>> order() {
        return Result.ok(experienceService.order());
    }

    /**
     * 保存简历经历完整顺序。
     *
     * @param orderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "cv:experience", targetId = "#orderDTO.ids")
    public Result<Void> reorder(@Valid @RequestBody IdListDTO orderDTO) {
        experienceService.reorder(orderDTO.getIds());
        log.info("保存简历经历排序成功，数量={}", orderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除简历经历。
     *
     * @param ids 所选简历经历 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("cv:experience:delete")
    @OperationLog(value = OperationType.DELETE, target = "cv:experience", targetId = "#ids")
    public Result<Void> delete(
            @RequestParam @Size(min = 1, max = 100) @UniqueElements
            List<@Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String> ids) {
        experienceService.delete(ids.stream().map(Long::valueOf).toList());
        log.info("批量删除简历经历成功，数量={}", ids.size());
        return Result.ok(null);
    }
}
