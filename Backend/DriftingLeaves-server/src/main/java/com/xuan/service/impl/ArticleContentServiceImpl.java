package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.ArticleContent;
import com.xuan.mapper.ArticleContentMapper;
import com.xuan.service.ArticleContentService;
import org.springframework.stereotype.Service;

/**
 * 文章正文服务实现
 */
@Service("articleContentService")
public class ArticleContentServiceImpl extends ServiceImpl<ArticleContentMapper, ArticleContent> implements ArticleContentService {
}
