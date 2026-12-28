package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.HomeSocialLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 社交链接 Mapper。
 */
@Mapper
public interface SocialMapper extends BaseMapper<HomeSocialLink> {

    /**
     * 按提交顺序一次更新全部社交链接。
     *
     * @param socialIds 校验后的完整 ID 列表
     */
    void updateSocialOrder(@Param("socialIds") List<Long> socialIds);
}
