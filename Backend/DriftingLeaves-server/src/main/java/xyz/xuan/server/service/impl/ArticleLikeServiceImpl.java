package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.server.mapper.ArticleLikeMapper;
import xyz.xuan.server.service.ArticleLikeService;
import xyz.xuan.server.service.ArticleReadService;

/**
 * 文章点赞服务实现
 */
@Service("articleLikeService")
@RequiredArgsConstructor
public class ArticleLikeServiceImpl extends ServiceImpl<ArticleLikeMapper, ArticleLike> implements ArticleLikeService {

    private final ArticleReadService articleReadService;
    private final ArticleLikeMapper articleLikeMapper;

    /**
     * 校验阅读权限后新增点赞，唯一索引冲突时保留原点赞时间
     *
     * @param articleId 文章 ID
     */
    @Override
    public void likeArticle(Long articleId) {
        Long userId = StpUtil.getLoginIdAsLong();
        articleReadService.checkArticleReadable(articleId);
        ArticleLike articleLike = ArticleLike.builder().articleId(articleId).userId(userId).build();
        try {
            articleLikeMapper.insert(articleLike);
        } catch (DuplicateKeyException exception) {
            // 同一用户重复点赞仍成功
        }
    }

    /**
     * 只删除本人的点赞，不存在时仍成功
     *
     * @param articleId 文章 ID
     */
    @Override
    public void unlikeArticle(Long articleId) {
        Long userId = StpUtil.getLoginIdAsLong();
        articleReadService.checkArticleReadable(articleId);
        lambdaUpdate()
                .eq(ArticleLike::getArticleId, articleId)
                .eq(ArticleLike::getUserId, userId)
                .remove();
    }
}
