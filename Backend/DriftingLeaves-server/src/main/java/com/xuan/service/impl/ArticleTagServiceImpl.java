package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.ArticleTag;
import com.xuan.mapper.ArticleTagMapper;
import com.xuan.service.ArticleTagService;
import org.springframework.stereotype.Service;

/**
 * 文章与标签关联服务实现
 */
@Service("articleTagService")
public class ArticleTagServiceImpl extends ServiceImpl<ArticleTagMapper, ArticleTag> implements ArticleTagService {
}
