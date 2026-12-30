package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.ArticleLike;
import com.xuan.mapper.ArticleLikeMapper;
import com.xuan.service.ArticleLikeService;
import org.springframework.stereotype.Service;

/**
 * 文章点赞服务实现
 */
@Service("articleLikeService")
public class ArticleLikeServiceImpl extends ServiceImpl<ArticleLikeMapper, ArticleLike> implements ArticleLikeService {
}
