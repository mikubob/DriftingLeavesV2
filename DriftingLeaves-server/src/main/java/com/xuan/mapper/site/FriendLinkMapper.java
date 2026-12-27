package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.BlogFriendLink;
import org.apache.ibatis.annotations.Mapper;

/**
 * 友链 Mapper。
 */
@Mapper
public interface FriendLinkMapper extends BaseMapper<BlogFriendLink> {
}
