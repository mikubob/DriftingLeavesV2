package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章标签 Mapper。
 */
@Mapper
public interface TagMapper extends BaseMapper<BlogTag> {
}
