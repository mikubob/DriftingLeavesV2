package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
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
     * @param experienceQueryDTO 简历经历筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("cv:experience:query")
    public Result<IPage<ExperienceVO>> pageExperiences(@Valid @ModelAttribute ExperienceQueryDTO experienceQueryDTO) {
        log.debug("分页查询后台简历经历，页码={}，每页条数={}", experienceQueryDTO.getPage(), experienceQueryDTO.getPageSize());
        return Result.ok(experienceService.pageExperiences(experienceQueryDTO));
    }

    /**
     * 新增简历经历。
     *
     * @param experienceDTO 简历经历表单
     * @return 含新 ID 的简历经历
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("cv:experience:create")
    @OperationLog(value = OperationType.CREATE, target = "cv:experience", targetId = "#result.data.experienceId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<ExperienceVO> addExperience(@Valid @RequestBody ExperienceDTO experienceDTO) {
        ExperienceVO result = experienceService.addExperience(experienceDTO);
        log.info("新增简历经历成功，简历经历 ID={}", result.getExperienceId());
        return Result.ok(result);
    }

    /**
     * 编辑简历经历。
     *
     * @param experienceId 简历经历 ID
     * @param experienceDTO 简历经历表单
     * @return 编辑后的简历经历
     */
    @PutMapping("/{experienceId}")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.UPDATE, target = "cv:experience", targetId = "#experienceId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<ExperienceVO> updateExperience(
            @PathVariable Long experienceId,
            @Valid @RequestBody ExperienceDTO experienceDTO) {
        ExperienceVO result = experienceService.updateExperience(experienceId, experienceDTO);
        log.info("编辑简历经历成功，简历经历 ID={}", experienceId);
        return Result.ok(result);
    }

    /**
     * 批量修改简历经历状态。
     *
     * @param experienceStatusDTO 所选记录和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.STATUS, target = "cv:experience", targetId = "#experienceStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateExperienceStatus(@Valid @RequestBody BinaryStatusDTO experienceStatusDTO) {
        experienceService.batchUpdateExperienceStatus(experienceStatusDTO.getIds(), experienceStatusDTO.getStatus());
        log.info("批量修改简历经历状态成功，数量={}，状态={}", experienceStatusDTO.getIds().size(), experienceStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 查询简历经历完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    @GetMapping("/order")
    @SaCheckPermission({"cv:experience:query", "cv:experience:update"})
    public Result<List<OrderItemVO>> getExperienceOrder() {
        log.debug("查询简历经历完整顺序");
        return Result.ok(experienceService.getExperienceOrder());
    }

    /**
     * 保存简历经历完整顺序。
     *
     * @param experienceOrderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("cv:experience:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "cv:experience", targetId = "#experienceOrderDTO.ids")
    public Result<Void> updateExperienceOrder(@Valid @RequestBody IdListDTO experienceOrderDTO) {
        experienceService.updateExperienceOrder(experienceOrderDTO.getIds());
        log.info("保存简历经历排序成功，数量={}", experienceOrderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除简历经历。
     *
     * @param experienceIds 所选简历经历 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("cv:experience:delete")
    @OperationLog(value = OperationType.DELETE, target = "cv:experience", targetId = "#experienceIds")
    public Result<Void> batchDeleteExperiences(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> experienceIds) {
        experienceService.batchDeleteExperiences(experienceIds);
        log.info("批量删除简历经历成功，数量={}", experienceIds.size());
        return Result.ok(null);
    }
}
