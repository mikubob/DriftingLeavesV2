package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.server.mapper.FriendLinkMapper;
import xyz.xuan.server.service.FriendLinkService;
import org.springframework.stereotype.Service;

/**
 * 友情链接服务实现
 */
@Service("friendLinkService")
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, FriendLink> implements FriendLinkService {
}
