package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.discussion.AdminCommentQueryDTO;
import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.dto.discussion.ReviewStatusDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.discussion.ICommentService;
import com.xuan.vo.discussion.CommentReviewVO;
import com.xuan.vo.discussion.ConversationVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端评论审核接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/comments")
@RequiredArgsConstructor
public class AdminCommentController {

    private final ICommentService commentService;

    /**
     * 分页查询后台评论。
     *
     * @param commentQueryDTO 评论筛选条件和分页参数
     * @return 最新的评论在前，未匹配时返回空页
     */
    @GetMapping
    @SaCheckPermission("blog:comment:query")
    public Result<Page<CommentReviewVO>> pageComments(
            @Valid @ModelAttribute AdminCommentQueryDTO commentQueryDTO) {
        log.debug("查询后台评论，页码={}，每页条数={}", commentQueryDTO.getPage(), commentQueryDTO.getPageSize());
        return Result.ok(commentService.pageComments(commentQueryDTO));
    }

    /**
     * 定位评论对话。
     *
     * @param commentId 目标评论 ID
     * @param conversationQueryDTO 回复分页参数，省略页码时定位目标
     * @return 根评论和一页回复
     */
    @GetMapping("/{commentId}/conversation")
    @SaCheckPermission("blog:comment:query")
    public Result<ConversationVO<CommentReviewVO>> getCommentConversation(
            @PathVariable Long commentId,
            @Valid @ModelAttribute ConversationQueryDTO conversationQueryDTO) {
        log.debug("定位评论对话，评论 ID={}", commentId);
        return Result.ok(commentService.getCommentConversation(commentId, conversationQueryDTO));
    }

    /**
     * 批量审核评论。
     *
     * @param reviewStatusDTO 所选评论 ID 和审核结果
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:comment:review")
    @OperationLog(value = OperationType.STATUS, target = "blog:comment", targetId = "#reviewStatusDTO.ids",
            fieldsKey = "reviewStatusDTO", fields = {"status"})
    public Result<Void> batchReviewComments(@Valid @RequestBody ReviewStatusDTO reviewStatusDTO) {
        commentService.batchReviewComments(reviewStatusDTO.getIds(), reviewStatusDTO.getStatus());
        log.info("审核评论成功，数量={}，状态={}", reviewStatusDTO.getIds().size(), reviewStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 批量删除评论及其全部回复。
     *
     * @param commentIds 所选评论 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:comment:moderate")
    @OperationLog(value = OperationType.DELETE, target = "blog:comment", targetId = "#commentIds")
    public Result<Void> batchDeleteComments(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> commentIds) {
        commentService.batchDeleteComments(commentIds);
        log.info("删除评论分支成功，选中数量={}", commentIds.size());
        return Result.ok(null);
    }
}
