package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.ArticleContent;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.service.ArticleContentService;
import org.springframework.stereotype.Service;

/**
 * 文章正文服务实现
 */
@Service("articleContentService")
public class ArticleContentServiceImpl extends ServiceImpl<ArticleContentMapper, ArticleContent> implements ArticleContentService {
}
