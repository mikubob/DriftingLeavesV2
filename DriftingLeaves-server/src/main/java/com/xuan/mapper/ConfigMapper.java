package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogSiteConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站点配置 Mapper。
 */
@Mapper
public interface ConfigMapper extends BaseMapper<BlogSiteConfig> {
}
