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
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.GuestbookMessageReplyDTO;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.GuestbookMessageQueryDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.GuestbookMessageDetailVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageListVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.GuestbookMessageService;

/**
 * 后台留言管理接口
 */
@RestController("adminGuestbookMessageController")
@RequestMapping("/admin/messages")
@RequiredArgsConstructor
public class GuestbookMessageController {

    private final GuestbookMessageService guestbookMessageService;

    /**
     * 按管理范围查询留言和回复
     *
     * @param guestbookMessageQueryDTO 分页和筛选条件
     * @return 留言和回复分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:leave-word:list")
    public ResponseResult<PageResult<GuestbookMessageListVO>> getAdminMessagePage(
            @Valid GuestbookMessageQueryDTO guestbookMessageQueryDTO) {
        return ResponseResult.ok(guestbookMessageService.getAdminMessagePage(guestbookMessageQueryDTO));
    }

    /**
     * 查询指定留言的讨论上下文
     *
     * @param id 留言 ID
     * @return 留言和上下文
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.GUESTBOOK_DETAILS)
    public ResponseResult<GuestbookMessageDetailVO> getGuestbookMessageDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(guestbookMessageService.getGuestbookMessageDetail(id));
    }

    /**
     * 通过后台回复留言
     *
     * @param id                       直接回复目标 ID
     * @param guestbookMessageReplyDTO 回复内容
     * @return 新回复 ID
     */
    @PostMapping("/{id}/replies")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:leave-word:reply")
    @LogOperation(action = OperationType.REPLY, targetType = "留言")
    public ResponseResult<Long> replyGuestbookMessage(
            @PathVariable @Positive Long id,
            @Valid @RequestBody GuestbookMessageReplyDTO guestbookMessageReplyDTO) {
        return ResponseResult.ok(guestbookMessageService.replyGuestbookMessage(id, guestbookMessageReplyDTO));
    }

    /**
     * 批量通过待审主留言
     *
     * @param batchIdDTO 留言 ID 列表
     * @return 审核结果
     */
    @PutMapping("/review")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:leave-word:review")
    @LogOperation(action = OperationType.REVIEW, targetType = "留言")
    public ResponseResult<Void> approveGuestbookMessages(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        guestbookMessageService.approveGuestbookMessages(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 永久删除选中的留言及其全部下级回复
     *
     * @param batchIdDTO 留言 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:leave-word:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "留言")
    public ResponseResult<Void> deleteGuestbookMessages(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        guestbookMessageService.deleteGuestbookMessages(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
