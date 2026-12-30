package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.ArticleLikeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文章点赞接口
 */
@RestController
@RequestMapping("/blog/articles/{articleId}/like")
@RequiredArgsConstructor
public class ArticleLikeController {

    private final ArticleLikeService articleLikeService;
}
