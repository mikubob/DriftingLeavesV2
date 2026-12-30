package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.FriendLink;
import xyz.xuan.mapper.FriendLinkMapper;
import xyz.xuan.service.FriendLinkService;
import org.springframework.stereotype.Service;

/**
 * 友情链接服务实现
 */
@Service("friendLinkService")
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, FriendLink> implements FriendLinkService {
}
