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
import xyz.xuan.pojo.dto.admin.SkillDTO;
import xyz.xuan.pojo.dto.admin.SkillQueryDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SkillVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.SkillService;

/**
 * 技能管理接口
 */
@RestController("adminSkillController")
@RequestMapping("/admin/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;
    private final FileRecordService fileRecordService;

    /**
     * 分页浏览或搜索技能
     *
     * @param skillQueryDTO 分页和筛选条件
     * @return 技能分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:list")
    public ResponseResult<PageResult<SkillVO>> getSkillPage(@Valid SkillQueryDTO skillQueryDTO) {
        return ResponseResult.ok(skillService.getSkillPage(skillQueryDTO));
    }

    /**
     * 查询技能详情
     *
     * @param id 技能 ID
     * @return 技能详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:details")
    public ResponseResult<SkillVO> getSkillDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(skillService.getSkillDetail(id));
    }

    /**
     * 新增技能
     *
     * @param skillDTO 技能表单
     * @return 新增技能的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.SKILL_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "技能")
    public ResponseResult<Long> addSkill(@Valid @RequestBody SkillDTO skillDTO) {
        Long skillId = skillService.addSkill(skillDTO);
        return ResponseResult.ok(skillId);
    }

    /**
     * 编辑技能
     *
     * @param id       技能 ID
     * @param skillDTO 技能表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.SKILL_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "技能")
    public ResponseResult<Void> updateSkill(@PathVariable @Positive Long id,
                                            @Valid @RequestBody SkillDTO skillDTO) {
        skillService.updateSkill(id, skillDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整技能的展示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "技能")
    public ResponseResult<Void> updateSkillOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        skillService.updateSkillOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏技能
     *
     * @param visibleDTO 技能 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "技能")
    public ResponseResult<Void> updateSkillVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        skillService.updateSkillVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除技能
     *
     * @param batchIdDTO 待删除的技能 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "技能")
    public ResponseResult<Void> deleteSkills(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        skillService.deleteSkills(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 上传并登记技能图标
     *
     * @param file 单张图片
     * @return 对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.SKILL_ADD, AuthConstants.SKILL_UPDATE})
    @LogOperation(action = OperationType.UPLOAD, targetType = "技能图标")
    public ResponseResult<ImageUploadVO> uploadSkillImage(@RequestParam("file") MultipartFile file) {
        Long uploaderId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return ResponseResult.ok(fileRecordService.uploadImage(file, UploadEnum.SKILL_ICON, uploaderId, null));
    }
}
