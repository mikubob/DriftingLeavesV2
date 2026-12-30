package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.FriendLinkGroup;
import xyz.xuan.mapper.FriendLinkGroupMapper;
import xyz.xuan.service.FriendLinkGroupService;
import org.springframework.stereotype.Service;

/**
 * 友链分组服务实现
 */
@Service("friendLinkGroupService")
public class FriendLinkGroupServiceImpl extends ServiceImpl<FriendLinkGroupMapper, FriendLinkGroup> implements FriendLinkGroupService {
}
