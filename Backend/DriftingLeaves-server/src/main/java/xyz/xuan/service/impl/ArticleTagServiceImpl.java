package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.ArticleTag;
import xyz.xuan.mapper.ArticleTagMapper;
import xyz.xuan.service.ArticleTagService;
import org.springframework.stereotype.Service;

/**
 * 文章与标签关联服务实现
 */
@Service("articleTagService")
public class ArticleTagServiceImpl extends ServiceImpl<ArticleTagMapper, ArticleTag> implements ArticleTagService {
}
