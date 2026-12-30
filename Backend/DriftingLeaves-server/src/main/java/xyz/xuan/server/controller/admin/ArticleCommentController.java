package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.ArticleCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评论管理接口
 */
@RestController("adminArticleCommentController")
@RequestMapping("/admin/comments")
@RequiredArgsConstructor
public class ArticleCommentController {

    private final ArticleCommentService articleCommentService;
}
