package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.ArticleCommentReplyDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.ArticleCommentQueryDTO;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.ArticleCommentResultVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentListVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentProgressVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.ArticleCommentService;

/**
 * 后台文章评论管理接口
 */
@RestController("adminArticleCommentController")
@RequestMapping("/admin/comments")
@RequiredArgsConstructor
public class ArticleCommentController {

    private final ArticleCommentService articleCommentService;

    /**
     * 按管理范围查询文章评论和回复
     *
     * @param articleCommentQueryDTO 分页和筛选条件
     * @return 评论和回复分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.COMMENT_LIST, "blog:comment:list:own"})
    public ResponseResult<PageResult<ArticleCommentListVO>> getAdminCommentPage(
            @Valid ArticleCommentQueryDTO articleCommentQueryDTO) {
        return ResponseResult.ok(articleCommentService.getAdminCommentPage(articleCommentQueryDTO));
    }

    /**
     * 查询指定评论的审核上下文
     *
     * @param id 评论 ID
     * @return 评论和上下文
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:comment:details")
    public ResponseResult<ArticleCommentDetailVO> getArticleCommentDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(articleCommentService.getArticleCommentDetail(id));
    }

    /**
     * 通过后台回复文章评论
     *
     * @param id                     直接回复目标 ID
     * @param articleCommentReplyDTO 回复内容
     * @return 新回复 ID 和审核状态
     */
    @PostMapping("/{id}/replies")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.COMMENT_REPLY, "blog:comment:reply:own"})
    @LogOperation(action = OperationType.REPLY, targetType = "文章评论")
    public ResponseResult<ArticleCommentResultVO> replyArticleComment(
            @PathVariable @Positive Long id,
            @Valid @RequestBody ArticleCommentReplyDTO articleCommentReplyDTO) {
        return ResponseResult.ok(articleCommentService.replyArticleComment(id, articleCommentReplyDTO));
    }

    /**
     * 查询本人文章下自己发出的回复进度
     *
     * @param articleId 本人文章 ID
     * @param pageQuery 分页条件
     * @return 本人回复进度分页结果
     */
    @GetMapping("/my-replies")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:comment:progress:own")
    public ResponseResult<PageResult<ArticleCommentProgressVO>> getMyReplyPage(
            @RequestParam @NotNull @Positive Long articleId,
            @Valid PageQuery pageQuery) {
        return ResponseResult.ok(articleCommentService.getMyReplyPage(articleId, pageQuery));
    }

    /**
     * 批量通过待审评论和回复
     *
     * @param batchIdDTO 评论 ID 列表
     * @return 审核结果
     */
    @PutMapping("/review")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:comment:review")
    @LogOperation(action = OperationType.REVIEW, targetType = "文章评论")
    public ResponseResult<Void> approveArticleComments(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        articleCommentService.approveArticleComments(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 永久删除选中的评论及其全部下级回复
     *
     * @param batchIdDTO 评论 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:comment:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "文章评论")
    public ResponseResult<Void> deleteArticleComments(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        articleCommentService.deleteArticleComments(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
