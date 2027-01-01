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
import xyz.xuan.pojo.dto.admin.FriendLinkGroupDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.FriendLinkGroupVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FriendLinkGroupService;

import java.util.List;

/**
 * 友链分组管理接口
 */
@RestController
@RequestMapping("/admin/link-groups")
@RequiredArgsConstructor
public class FriendLinkGroupController {

    private final FriendLinkGroupService friendLinkGroupService;

    /**
     * 查询全部友链分组
     *
     * @return 按显示顺序排列的分组列表
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:group:list")
    public ResponseResult<List<FriendLinkGroupVO>> getFriendLinkGroups() {
        return ResponseResult.ok(friendLinkGroupService.getFriendLinkGroups());
    }

    /**
     * 新增友链分组
     *
     * @param friendLinkGroupDTO 分组表单
     * @return 新增分组的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:group:add")
    @LogOperation(action = OperationType.ADD, targetType = "友链分组")
    public ResponseResult<Long> addFriendLinkGroup(@Valid @RequestBody FriendLinkGroupDTO friendLinkGroupDTO) {
        Long friendLinkGroupId = friendLinkGroupService.addFriendLinkGroup(friendLinkGroupDTO.getName());
        return ResponseResult.ok(friendLinkGroupId);
    }

    /**
     * 修改友链分组名称
     *
     * @param id                 分组 ID
     * @param friendLinkGroupDTO 分组表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:group:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "友链分组")
    public ResponseResult<Void> updateFriendLinkGroup(@PathVariable @Positive Long id,
                                                     @Valid @RequestBody FriendLinkGroupDTO friendLinkGroupDTO) {
        friendLinkGroupService.updateFriendLinkGroup(id, friendLinkGroupDTO.getName());
        return ResponseResult.ok();
    }

    /**
     * 调整友链分组的显示顺序
     *
     * @param batchOrderDTO 分组排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:group:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "友链分组")
    public ResponseResult<Void> updateFriendLinkGroupOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        friendLinkGroupService.updateFriendLinkGroupOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量删除友链分组
     *
     * @param batchIdDTO 待删除的分组 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:group:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "友链分组")
    public ResponseResult<Void> deleteFriendLinkGroups(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        friendLinkGroupService.deleteFriendLinkGroups(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
