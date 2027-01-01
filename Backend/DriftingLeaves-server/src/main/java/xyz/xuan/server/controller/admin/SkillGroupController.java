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
import xyz.xuan.pojo.dto.admin.CvGroupDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.CvGroupVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.SkillGroupService;

import java.util.List;

/**
 * 技能分组管理接口
 */
@RestController
@RequestMapping("/admin/skill-groups")
@RequiredArgsConstructor
public class SkillGroupController {

    private final SkillGroupService skillGroupService;

    /**
     * 查询全部技能分组
     *
     * @return 按显示顺序排列的分组列表
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:group:list")
    public ResponseResult<List<CvGroupVO>> getSkillGroups() {
        return ResponseResult.ok(skillGroupService.getSkillGroups());
    }

    /**
     * 新增技能分组
     *
     * @param skillGroupDTO 分组表单
     * @return 新增分组的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:group:add")
    @LogOperation(action = OperationType.ADD, targetType = "技能分组")
    public ResponseResult<Long> addSkillGroup(@Valid @RequestBody CvGroupDTO skillGroupDTO) {
        Long skillGroupId = skillGroupService.addSkillGroup(skillGroupDTO.getName());
        return ResponseResult.ok(skillGroupId);
    }

    /**
     * 修改技能分组名称
     *
     * @param id            分组 ID
     * @param skillGroupDTO 分组表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:group:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "技能分组")
    public ResponseResult<Void> updateSkillGroup(@PathVariable @Positive Long id,
                                                @Valid @RequestBody CvGroupDTO skillGroupDTO) {
        skillGroupService.updateSkillGroup(id, skillGroupDTO.getName());
        return ResponseResult.ok();
    }

    /**
     * 调整技能分组的显示顺序
     *
     * @param batchOrderDTO 分组排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:group:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "技能分组")
    public ResponseResult<Void> updateSkillGroupOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        skillGroupService.updateSkillGroupOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量删除技能分组
     *
     * @param batchIdDTO 待删除的分组 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "cv:skill:group:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "技能分组")
    public ResponseResult<Void> deleteSkillGroups(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        skillGroupService.deleteSkillGroups(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
