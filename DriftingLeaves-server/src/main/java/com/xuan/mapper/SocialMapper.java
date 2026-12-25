package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.HomeSocialLink;
import com.xuan.vo.site.PublicSocialVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 社交链接 Mapper。
 */
@Mapper
public interface SocialMapper extends BaseMapper<HomeSocialLink> {

    /**
     * 查询已启用的社交链接。
     *
     * @return 按排序值和 ID 升序排列的社交链接
     */
    List<PublicSocialVO> listPublicSocials();
}
