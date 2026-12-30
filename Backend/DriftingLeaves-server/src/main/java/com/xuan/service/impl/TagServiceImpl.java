package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Tag;
import com.xuan.mapper.TagMapper;
import com.xuan.service.TagService;
import org.springframework.stereotype.Service;

/**
 * 文章标签服务实现
 */
@Service("tagService")
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {
}
