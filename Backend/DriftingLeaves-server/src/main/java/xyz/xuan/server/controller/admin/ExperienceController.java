package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.BatchOrderDTO;
import xyz.xuan.pojo.dto.admin.ExperienceDTO;
import xyz.xuan.pojo.dto.admin.ExperienceQueryDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.ExperienceDetailVO;
import xyz.xuan.pojo.vo.admin.ExperienceListVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.ExperienceService;
import xyz.xuan.server.service.FileRecordService;

/**
 * 经历管理接口
 */
@RestController("adminExperienceController")
@RequestMapping("/admin/experiences")
@RequiredArgsConstructor
public class ExperienceController {

    private final ExperienceService experienceService;
    private final FileRecordService fileRecordService;

    /**
     * 分页浏览或搜索经历
     *
     * @param experienceQueryDTO 分页和筛选条件
     * @return 经历分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:list")
    public ResponseResult<PageResult<ExperienceListVO>> getExperiencePage(@Valid ExperienceQueryDTO experienceQueryDTO) {
        return ResponseResult.ok(experienceService.getExperiencePage(experienceQueryDTO));
    }

    /**
     * 查询经历详情
     *
     * @param id 经历 ID
     * @return 经历详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:details")
    public ResponseResult<ExperienceDetailVO> getExperienceDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(experienceService.getExperienceDetail(id));
    }

    /**
     * 新增经历
     *
     * @param experienceDTO 经历表单
     * @return 新增经历的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.EXPERIENCE_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "经历")
    public ResponseResult<Long> addExperience(@Valid @RequestBody ExperienceDTO experienceDTO) {
        Long experienceId = experienceService.addExperience(experienceDTO);
        return ResponseResult.ok(experienceId);
    }

    /**
     * 编辑经历
     *
     * @param id            经历 ID
     * @param experienceDTO 经历表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.EXPERIENCE_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "经历")
    public ResponseResult<Void> updateExperience(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody ExperienceDTO experienceDTO) {
        experienceService.updateExperience(id, experienceDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整经历的展示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "经历")
    public ResponseResult<Void> updateExperienceOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        experienceService.updateExperienceOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏经历
     *
     * @param visibleDTO 经历 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "经历")
    public ResponseResult<Void> updateExperienceVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        experienceService.updateExperienceVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除经历
     *
     * @param batchIdDTO 待删除的经历 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:experience:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "经历")
    public ResponseResult<Void> deleteExperiences(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        experienceService.deleteExperiences(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 上传并登记经历 Logo
     *
     * @param file 单张图片
     * @return 对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.EXPERIENCE_ADD, AuthConstants.EXPERIENCE_UPDATE})
    @LogOperation(action = OperationType.UPLOAD, targetType = "经历 Logo")
    public ResponseResult<ImageUploadVO> uploadExperienceImage(@RequestParam("file") MultipartFile file) {
        Long uploaderId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return ResponseResult.ok(fileRecordService.uploadImage(file, UploadEnum.EXPERIENCE_LOGO, uploaderId, null));
    }
}
