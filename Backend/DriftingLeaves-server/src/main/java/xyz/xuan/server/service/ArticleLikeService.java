package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.ArticleLike;

/**
 * 文章点赞服务
 */
public interface ArticleLikeService extends IService<ArticleLike> {

    /**
     * 为可读文章点赞
     *
     * @param articleId 文章 ID
     */
    void likeArticle(Long articleId);

    /**
     * 取消本人对可读文章的点赞
     *
     * @param articleId 文章 ID
     */
    void unlikeArticle(Long articleId);
}
