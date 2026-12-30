package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.ArticleComment;
import com.xuan.mapper.ArticleCommentMapper;
import com.xuan.service.ArticleCommentService;
import org.springframework.stereotype.Service;

/**
 * 文章评论服务实现
 */
@Service("articleCommentService")
public class ArticleCommentServiceImpl extends ServiceImpl<ArticleCommentMapper, ArticleComment> implements ArticleCommentService {
}
