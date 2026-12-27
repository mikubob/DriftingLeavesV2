package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.BlogSiteConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站点配置 Mapper。
 */
@Mapper
public interface ConfigMapper extends BaseMapper<BlogSiteConfig> {
}
