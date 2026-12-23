package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章分类 Mapper。
 */
@Mapper
public interface CategoryMapper extends BaseMapper<BlogCategory> {
}
