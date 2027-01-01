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
import xyz.xuan.pojo.dto.admin.FriendLinkDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkQueryDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkReviewDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.FriendLinkDetailVO;
import xyz.xuan.pojo.vo.admin.FriendLinkListVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.FriendLinkService;

/**
 * 友链管理接口
 */
@RestController("adminFriendLinkController")
@RequestMapping("/admin/links")
@RequiredArgsConstructor
public class FriendLinkController {

    private final FriendLinkService friendLinkService;
    private final FileRecordService fileRecordService;

    /**
     * 分页浏览或搜索友链
     *
     * @param friendLinkQueryDTO 分页和筛选条件
     * @return 友链分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:list")
    public ResponseResult<PageResult<FriendLinkListVO>> getFriendLinkPage(@Valid FriendLinkQueryDTO friendLinkQueryDTO) {
        return ResponseResult.ok(friendLinkService.getFriendLinkPage(friendLinkQueryDTO));
    }

    /**
     * 查询友链详情
     *
     * @param id 友链 ID
     * @return 友链详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:details")
    public ResponseResult<FriendLinkDetailVO> getFriendLinkDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(friendLinkService.getFriendLinkDetail(id));
    }

    /**
     * 新增友链
     *
     * @param friendLinkDTO 友链表单
     * @return 新增友链的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.FRIEND_LINK_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "友链")
    public ResponseResult<Long> addFriendLink(@Valid @RequestBody FriendLinkDTO friendLinkDTO) {
        Long friendLinkId = friendLinkService.addFriendLink(friendLinkDTO);
        return ResponseResult.ok(friendLinkId);
    }

    /**
     * 编辑友链
     *
     * @param id            友链 ID
     * @param friendLinkDTO 友链表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.FRIEND_LINK_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "友链")
    public ResponseResult<Void> updateFriendLink(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody FriendLinkDTO friendLinkDTO) {
        friendLinkService.updateFriendLink(id, friendLinkDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整友链的展示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "友链")
    public ResponseResult<Void> updateFriendLinkOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        friendLinkService.updateFriendLinkOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏友链
     *
     * @param visibleDTO 友链 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "友链")
    public ResponseResult<Void> updateFriendLinkVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        friendLinkService.updateFriendLinkVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除友链
     *
     * @param batchIdDTO 待删除的友链 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:link:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "友链")
    public ResponseResult<Void> deleteFriendLinks(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        friendLinkService.deleteFriendLinks(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 批量通过待审申请并指定分组
     *
     * @param friendLinkReviewDTO 申请 ID 列表和目标分组
     * @return 审核结果
     */
    @PutMapping("/review")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.FRIEND_LINK_REVIEW)
    @LogOperation(action = OperationType.REVIEW, targetType = "友链")
    public ResponseResult<Void> approveFriendLinks(@Valid @RequestBody FriendLinkReviewDTO friendLinkReviewDTO) {
        friendLinkService.approveFriendLinks(friendLinkReviewDTO.getIds(), friendLinkReviewDTO.getGroupId());
        return ResponseResult.ok();
    }

    /**
     * 上传并登记友链 Logo
     *
     * @param file 单张图片
     * @return 对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.FRIEND_LINK_ADD, AuthConstants.FRIEND_LINK_UPDATE})
    @LogOperation(action = OperationType.UPLOAD, targetType = "友链 Logo")
    public ResponseResult<ImageUploadVO> uploadFriendLinkImage(@RequestParam("file") MultipartFile file) {
        Long uploaderId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return ResponseResult.ok(fileRecordService.uploadImage(file, UploadEnum.LINK_LOGO, uploaderId, null));
    }
}
