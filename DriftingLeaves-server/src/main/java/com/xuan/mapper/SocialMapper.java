package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.HomeSocialLink;
import org.apache.ibatis.annotations.Mapper;

/**
 * 社交链接 Mapper。
 */
@Mapper
public interface SocialMapper extends BaseMapper<HomeSocialLink> {
}
