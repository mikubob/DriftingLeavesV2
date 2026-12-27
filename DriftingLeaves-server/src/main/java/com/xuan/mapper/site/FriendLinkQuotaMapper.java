package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.BlogFriendLinkQuota;
import org.apache.ibatis.annotations.Mapper;

/**
 * 友链申请次数 Mapper。
 */
@Mapper
public interface FriendLinkQuotaMapper extends BaseMapper<BlogFriendLinkQuota> {
}
