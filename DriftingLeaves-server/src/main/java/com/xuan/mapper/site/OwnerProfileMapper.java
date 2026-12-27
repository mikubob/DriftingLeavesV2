package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.SiteOwnerProfile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站长名片 Mapper。
 */
@Mapper
public interface OwnerProfileMapper extends BaseMapper<SiteOwnerProfile> {
}
