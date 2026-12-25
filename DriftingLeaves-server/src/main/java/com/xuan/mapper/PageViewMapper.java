package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogPageView;
import org.apache.ibatis.annotations.Mapper;

/**
 * 页面浏览明细 Mapper。
 */
@Mapper
public interface PageViewMapper extends BaseMapper<BlogPageView> {
}
