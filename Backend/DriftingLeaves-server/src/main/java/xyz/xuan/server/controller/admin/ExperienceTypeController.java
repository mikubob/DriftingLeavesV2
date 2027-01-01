package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.BatchOrderDTO;
import xyz.xuan.pojo.dto.admin.ExperienceTypeDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.ExperienceTypeVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.ExperienceTypeService;

import java.util.List;

/**
 * 经历类型管理接口
 */
@RestController
@RequestMapping("/admin/experience-types")
@RequiredArgsConstructor
public class ExperienceTypeController {

    private final ExperienceTypeService experienceTypeService;

    /**
     * 查询全部经历类型
     *
     * @return 按显示顺序排列的类型列表
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:type:list")
    public ResponseResult<List<ExperienceTypeVO>> getExperienceTypes() {
        return ResponseResult.ok(experienceTypeService.getExperienceTypes());
    }

    /**
     * 新增经历类型
     *
     * @param experienceTypeDTO 类型表单
     * @return 新增类型的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:type:add")
    @LogOperation(action = OperationType.ADD, targetType = "经历类型")
    public ResponseResult<Long> addExperienceType(@Valid @RequestBody ExperienceTypeDTO experienceTypeDTO) {
        Long experienceTypeId = experienceTypeService.addExperienceType(experienceTypeDTO.getName());
        return ResponseResult.ok(experienceTypeId);
    }

    /**
     * 修改经历类型名称
     *
     * @param id                类型 ID
     * @param experienceTypeDTO 类型表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:type:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "经历类型")
    public ResponseResult<Void> updateExperienceType(@PathVariable @Positive Long id,
                                                     @Valid @RequestBody ExperienceTypeDTO experienceTypeDTO) {
        experienceTypeService.updateExperienceType(id, experienceTypeDTO.getName());
        return ResponseResult.ok();
    }

    /**
     * 调整经历类型的显示顺序
     *
     * @param batchOrderDTO 类型排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:type:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "经历类型")
    public ResponseResult<Void> updateExperienceTypeOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        experienceTypeService.updateExperienceTypeOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量删除经历类型
     *
     * @param batchIdDTO 待删除的类型 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:type:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "经历类型")
    public ResponseResult<Void> deleteExperienceTypes(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        experienceTypeService.deleteExperienceTypes(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
