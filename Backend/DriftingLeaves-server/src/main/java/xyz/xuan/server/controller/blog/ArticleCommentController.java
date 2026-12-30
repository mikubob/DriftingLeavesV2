package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.ArticleCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文章评论与回复接口
 */
@RestController("blogArticleCommentController")
@RequestMapping("/blog/articles/{articleId}/comments")
@RequiredArgsConstructor
public class ArticleCommentController {

    private final ArticleCommentService articleCommentService;
}
