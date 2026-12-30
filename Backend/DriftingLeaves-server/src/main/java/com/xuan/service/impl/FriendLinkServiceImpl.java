package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.FriendLink;
import com.xuan.mapper.FriendLinkMapper;
import com.xuan.service.FriendLinkService;
import org.springframework.stereotype.Service;

/**
 * 友情链接服务实现
 */
@Service("friendLinkService")
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, FriendLink> implements FriendLinkService {
}
