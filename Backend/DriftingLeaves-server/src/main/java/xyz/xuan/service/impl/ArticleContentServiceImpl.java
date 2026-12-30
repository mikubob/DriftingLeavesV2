package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.ArticleContent;
import xyz.xuan.mapper.ArticleContentMapper;
import xyz.xuan.service.ArticleContentService;
import org.springframework.stereotype.Service;

/**
 * 文章正文服务实现
 */
@Service("articleContentService")
public class ArticleContentServiceImpl extends ServiceImpl<ArticleContentMapper, ArticleContent> implements ArticleContentService {
}
