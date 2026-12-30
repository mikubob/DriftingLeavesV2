package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.server.mapper.ArticleLikeMapper;
import xyz.xuan.server.service.ArticleLikeService;
import org.springframework.stereotype.Service;

/**
 * 文章点赞服务实现
 */
@Service("articleLikeService")
public class ArticleLikeServiceImpl extends ServiceImpl<ArticleLikeMapper, ArticleLike> implements ArticleLikeService {
}
