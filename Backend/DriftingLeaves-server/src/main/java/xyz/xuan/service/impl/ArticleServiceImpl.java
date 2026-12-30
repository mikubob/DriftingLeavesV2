package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Article;
import xyz.xuan.mapper.ArticleMapper;
import xyz.xuan.service.ArticleService;
import org.springframework.stereotype.Service;

/**
 * 文章服务实现
 */
@Service("articleService")
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {
}
