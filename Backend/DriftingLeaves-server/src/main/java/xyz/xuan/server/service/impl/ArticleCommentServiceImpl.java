package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.service.ArticleCommentService;
import org.springframework.stereotype.Service;

/**
 * 文章评论服务实现
 */
@Service("articleCommentService")
public class ArticleCommentServiceImpl extends ServiceImpl<ArticleCommentMapper, ArticleComment> implements ArticleCommentService {
}
