package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.SiteOwnerProfile;
import com.xuan.vo.site.ProfileVO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站长名片 Mapper。
 */
@Mapper
public interface OwnerProfileMapper extends BaseMapper<SiteOwnerProfile> {

    /**
     * 查询站长公开名片。
     *
     * @return 公开名片，未设置时为空
     */
    ProfileVO selectPublicProfile();
}
