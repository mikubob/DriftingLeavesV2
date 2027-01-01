package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.annotation.SaCheckLogin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.blog.ArticleCommentDTO;
import xyz.xuan.pojo.vo.ArticleCommentResultVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentVO;
import xyz.xuan.server.service.ArticleCommentService;

/**
 * 博客文章评论与回复接口
 */
@RestController("blogArticleCommentController")
@RequestMapping("/blog/articles/{articleId}/comments")
@RequiredArgsConstructor
public class ArticleCommentController {

    private final ArticleCommentService articleCommentService;

    /**
     * 查询可读文章的主评论和回复
     *
     * @param articleId 文章 ID
     * @param pageQuery 分页条件
     * @return 主评论分页结果
     */
    @GetMapping
    public ResponseResult<PageResult<ArticleCommentVO>> getArticleCommentPage(
            @PathVariable @Positive Long articleId,
            @Valid PageQuery pageQuery) {
        return ResponseResult.ok(articleCommentService.getArticleCommentPage(articleId, pageQuery));
    }

    /**
     * 发表主评论或回复已通过的评论
     *
     * @param articleId         文章 ID
     * @param articleCommentDTO 评论内容和直接目标
     * @return 新评论 ID 和审核状态
     */
    @PostMapping
    @SaCheckLogin
    public ResponseResult<ArticleCommentResultVO> addArticleComment(
            @PathVariable @Positive Long articleId,
            @Valid @RequestBody ArticleCommentDTO articleCommentDTO) {
        return ResponseResult.ok(articleCommentService.addArticleComment(articleId, articleCommentDTO));
    }
}
