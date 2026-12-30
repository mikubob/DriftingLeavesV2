package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Article;
import com.xuan.mapper.ArticleMapper;
import com.xuan.service.ArticleService;
import org.springframework.stereotype.Service;

/**
 * 文章服务实现
 */
@Service("articleService")
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {
}
