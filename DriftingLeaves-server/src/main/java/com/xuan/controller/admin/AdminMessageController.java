package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.discussion.AdminMessageQueryDTO;
import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.dto.discussion.MessageReplyDTO;
import com.xuan.dto.discussion.ReviewStatusDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.discussion.IMessageService;
import com.xuan.vo.discussion.ConversationVO;
import com.xuan.vo.discussion.OwnMessageVO;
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
 * 管理端留言审核接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/messages")
@RequiredArgsConstructor
public class AdminMessageController {

    private final IMessageService messageService;

    /**
     * 分页查询后台留言。
     *
     * @param messageQueryDTO 留言筛选条件和分页参数
     * @return 最新的留言在前，未匹配时返回空页
     */
    @GetMapping
    @SaCheckPermission("blog:message:query")
    public Result<Page<OwnMessageVO>> pageMessages(
            @Valid @ModelAttribute AdminMessageQueryDTO messageQueryDTO) {
        log.debug("查询后台留言，页码={}，每页条数={}", messageQueryDTO.getPage(), messageQueryDTO.getPageSize());
        return Result.ok(messageService.pageMessages(messageQueryDTO));
    }

    /**
     * 定位留言对话。
     *
     * @param messageId 目标留言 ID
     * @param conversationQueryDTO 回复分页参数，省略页码时定位目标
     * @return 根留言和一页回复
     */
    @GetMapping("/{messageId}/conversation")
    @SaCheckPermission("blog:message:query")
    public Result<ConversationVO<OwnMessageVO>> getMessageConversation(
            @PathVariable Long messageId,
            @Valid @ModelAttribute ConversationQueryDTO conversationQueryDTO) {
        log.debug("定位留言对话，留言 ID={}", messageId);
        return Result.ok(messageService.getMessageConversation(messageId, conversationQueryDTO));
    }

    /**
     * 批量审核留言。
     *
     * @param reviewStatusDTO 所选留言 ID 和审核结果
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:message:review")
    @OperationLog(value = OperationType.STATUS, target = "blog:message", targetId = "#reviewStatusDTO.ids",
            fieldsKey = "reviewStatusDTO", fields = {"status"})
    public Result<Void> batchReviewMessages(@Valid @RequestBody ReviewStatusDTO reviewStatusDTO) {
        messageService.batchReviewMessages(reviewStatusDTO.getIds(), reviewStatusDTO.getStatus());
        log.info("审核留言成功，数量={}，状态={}", reviewStatusDTO.getIds().size(), reviewStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 批量删除留言及其全部回复。
     *
     * @param messageIds 所选留言 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:message:moderate")
    @OperationLog(value = OperationType.DELETE, target = "blog:message", targetId = "#messageIds")
    public Result<Void> batchDeleteMessages(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> messageIds) {
        messageService.batchDeleteMessages(messageIds);
        log.info("删除留言分支成功，选中数量={}", messageIds.size());
        return Result.ok(null);
    }

    /**
     * 回复已通过的留言。
     *
     * @param messageId 直接回复的留言 ID
     * @param messageReplyDTO 正文、格式与通知选择
     * @return 以当前账号署名的新回复
     */
    @PostMapping("/{messageId}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:message:review")
    @OperationLog(value = OperationType.CREATE, target = "blog:message", targetId = "#result.data.messageId")
    public Result<OwnMessageVO> replyMessage(
            @PathVariable Long messageId,
            @Valid @RequestBody MessageReplyDTO messageReplyDTO) {
        OwnMessageVO reply = messageService.replyMessage(messageId, messageReplyDTO);
        log.info("后台回复留言成功，留言 ID={}", reply.getMessageId());
        return Result.ok(reply);
    }
}
