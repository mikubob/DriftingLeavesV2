package xyz.xuan.server.controller.blog;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.server.service.ArticleLikeService;

/**
 * 文章点赞接口
 */
@RestController
@RequestMapping("/blog/articles/{articleId}/like")
@RequiredArgsConstructor
public class ArticleLikeController {

    private final ArticleLikeService articleLikeService;

    /**
     * 为当前可读的文章点赞
     *
     * @param articleId 文章 ID
     * @return 点赞结果
     */
    @PostMapping
    public ResponseResult<Void> likeArticle(@PathVariable @Positive Long articleId) {
        articleLikeService.likeArticle(articleId);
        return ResponseResult.ok();
    }

    /**
     * 取消当前用户对文章的点赞
     *
     * @param articleId 文章 ID
     * @return 取消结果
     */
    @DeleteMapping
    public ResponseResult<Void> unlikeArticle(@PathVariable @Positive Long articleId) {
        articleLikeService.unlikeArticle(articleId);
        return ResponseResult.ok();
    }
}
