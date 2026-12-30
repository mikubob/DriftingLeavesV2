package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.service.ArticleService;
import org.springframework.stereotype.Service;

/**
 * 文章服务实现
 */
@Service("articleService")
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {
}
