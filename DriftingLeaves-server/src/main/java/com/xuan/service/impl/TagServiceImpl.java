package com.xuan.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.BlogTag;
import com.xuan.mapper.TagMapper;
import com.xuan.service.ITagService;
import com.xuan.vo.AdminTagVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 标签服务实现类。
 */
@Service
public class TagServiceImpl extends ServiceImpl<TagMapper, BlogTag> implements ITagService {

    /**
     * 查询全部标签
     *
     * @return 标签列表
     */
    @Override
    public List<AdminTagVO> listTags() {
        // 1. 构建查询条件，按标签 ID 升序排列。
        LambdaQueryWrapper<BlogTag> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.orderByAsc(BlogTag::getTagId);

        // 2. 查询全部标签并转换为后台标签列表。
        return list(queryWrapper).stream().map(AdminTagVO::from).toList();
    }
}
