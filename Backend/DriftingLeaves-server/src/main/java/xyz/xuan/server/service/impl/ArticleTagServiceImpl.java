package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.server.mapper.ArticleTagMapper;
import xyz.xuan.server.service.ArticleTagService;
import org.springframework.stereotype.Service;

/**
 * 文章与标签关联服务实现
 */
@Service("articleTagService")
public class ArticleTagServiceImpl extends ServiceImpl<ArticleTagMapper, ArticleTag> implements ArticleTagService {
}
