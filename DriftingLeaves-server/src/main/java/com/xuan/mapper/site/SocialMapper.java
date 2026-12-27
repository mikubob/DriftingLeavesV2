package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.HomeSocialLink;
import org.apache.ibatis.annotations.Mapper;

/**
 * 社交链接 Mapper。
 */
@Mapper
public interface SocialMapper extends BaseMapper<HomeSocialLink> {
}
