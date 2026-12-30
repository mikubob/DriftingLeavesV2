package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.ArticleComment;
import xyz.xuan.mapper.ArticleCommentMapper;
import xyz.xuan.service.ArticleCommentService;
import org.springframework.stereotype.Service;

/**
 * 文章评论服务实现
 */
@Service("articleCommentService")
public class ArticleCommentServiceImpl extends ServiceImpl<ArticleCommentMapper, ArticleComment> implements ArticleCommentService {
}
