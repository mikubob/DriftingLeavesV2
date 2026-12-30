package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.FriendLinkGroup;
import com.xuan.mapper.FriendLinkGroupMapper;
import com.xuan.service.FriendLinkGroupService;
import org.springframework.stereotype.Service;

/**
 * 友链分组服务实现
 */
@Service("friendLinkGroupService")
public class FriendLinkGroupServiceImpl extends ServiceImpl<FriendLinkGroupMapper, FriendLinkGroup> implements FriendLinkGroupService {
}
