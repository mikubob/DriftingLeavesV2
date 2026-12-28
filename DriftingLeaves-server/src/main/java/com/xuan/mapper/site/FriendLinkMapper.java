package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.BlogFriendLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 友链 Mapper。
 */
@Mapper
public interface FriendLinkMapper extends BaseMapper<BlogFriendLink> {

    /**
     * 按提交顺序一次更新全部友链。
     *
     * @param linkIds 校验后的完整 ID 列表
     */
    void updateFriendLinkOrder(@Param("linkIds") List<Long> linkIds);
}
