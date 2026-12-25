package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogSiteConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站点配置 Mapper。
 */
@Mapper
public interface ConfigMapper extends BaseMapper<BlogSiteConfig> {

    /**
     * 只读取明确公开的 site 配置。
     *
     * @return 公开设置 JSON，未公开时为空
     */
    String selectPublicSite();
}
