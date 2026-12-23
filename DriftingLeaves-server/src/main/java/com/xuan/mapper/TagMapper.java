package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章标签 Mapper。
 */
@Mapper
public interface TagMapper extends BaseMapper<BlogTag> {
}
