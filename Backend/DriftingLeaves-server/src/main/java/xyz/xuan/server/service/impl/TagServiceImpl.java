package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Tag;
import xyz.xuan.server.mapper.TagMapper;
import xyz.xuan.server.service.TagService;
import org.springframework.stereotype.Service;

/**
 * 文章标签服务实现
 */
@Service("tagService")
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {
}
