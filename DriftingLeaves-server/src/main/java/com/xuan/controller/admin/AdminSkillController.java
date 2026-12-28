package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.site.SkillDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.ISkillService;
import com.xuan.vo.site.SkillVO;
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
 * 管理端简历技能接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/skills")
@RequiredArgsConstructor
public class AdminSkillController {

    private final ISkillService skillService;

    /**
     * 查询后台简历技能。
     *
     * @param skillQueryDTO 简历技能筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    @GetMapping
    @SaCheckPermission("cv:skill:query")
    public Result<List<SkillVO>> listSkills(@Valid @ModelAttribute CatalogQueryDTO skillQueryDTO) {
        log.debug("查询后台简历技能");
        return Result.ok(skillService.listSkills(skillQueryDTO));
    }

    /**
     * 新增简历技能。
     *
     * @param skillDTO 简历技能表单
     * @return 含新 ID 的简历技能
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("cv:skill:create")
    @OperationLog(value = OperationType.CREATE, target = "cv:skill", targetId = "#result.data.skillId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<SkillVO> addSkill(@Valid @RequestBody SkillDTO skillDTO) {
        SkillVO result = skillService.addSkill(skillDTO);
        log.info("新增简历技能成功，简历技能 ID={}", result.getSkillId());
        return Result.ok(result);
    }

    /**
     * 编辑简历技能。
     *
     * @param skillId 简历技能 ID
     * @param skillDTO 简历技能表单
     * @return 编辑后的简历技能
     */
    @PutMapping("/{skillId}")
    @SaCheckPermission("cv:skill:update")
    @OperationLog(value = OperationType.UPDATE, target = "cv:skill", targetId = "#skillId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<SkillVO> updateSkill(
            @PathVariable Long skillId,
            @Valid @RequestBody SkillDTO skillDTO) {
        SkillVO result = skillService.updateSkill(skillId, skillDTO);
        log.info("编辑简历技能成功，简历技能 ID={}", skillId);
        return Result.ok(result);
    }

    /**
     * 批量修改简历技能状态。
     *
     * @param skillStatusDTO 所选记录和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("cv:skill:update")
    @OperationLog(value = OperationType.STATUS, target = "cv:skill", targetId = "#skillStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateSkillStatus(@Valid @RequestBody BinaryStatusDTO skillStatusDTO) {
        skillService.batchUpdateSkillStatus(skillStatusDTO.getIds(), skillStatusDTO.getStatus());
        log.info("批量修改简历技能状态成功，数量={}，状态={}", skillStatusDTO.getIds().size(), skillStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 保存简历技能完整顺序。
     *
     * @param skillOrderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("cv:skill:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "cv:skill", targetId = "#skillOrderDTO.ids")
    public Result<Void> updateSkillOrder(@Valid @RequestBody IdListDTO skillOrderDTO) {
        skillService.updateSkillOrder(skillOrderDTO.getIds());
        log.info("保存简历技能排序成功，数量={}", skillOrderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除简历技能。
     *
     * @param skillIds 所选简历技能 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("cv:skill:delete")
    @OperationLog(value = OperationType.DELETE, target = "cv:skill", targetId = "#skillIds")
    public Result<Void> batchDeleteSkills(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> skillIds) {
        skillService.batchDeleteSkills(skillIds);
        log.info("批量删除简历技能成功，数量={}", skillIds.size());
        return Result.ok(null);
    }
}
