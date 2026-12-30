package xyz.xuan.controller.admin;

import xyz.xuan.service.ArticleCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评论管理接口
 */
@RestController
@RequestMapping("/admin/comments")
@RequiredArgsConstructor
public class CommentController {

    private final ArticleCommentService articleCommentService;
}
