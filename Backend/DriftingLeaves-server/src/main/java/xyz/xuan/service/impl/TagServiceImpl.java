package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Tag;
import xyz.xuan.mapper.TagMapper;
import xyz.xuan.service.TagService;
import org.springframework.stereotype.Service;

/**
 * 文章标签服务实现
 */
@Service("tagService")
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {
}
