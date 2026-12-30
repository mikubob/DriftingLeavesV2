package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.SocialLink;
import xyz.xuan.server.mapper.SocialLinkMapper;
import xyz.xuan.server.service.SocialLinkService;
import org.springframework.stereotype.Service;

/**
 * 社交链接服务实现
 */
@Service("socialLinkService")
public class SocialLinkServiceImpl extends ServiceImpl<SocialLinkMapper, SocialLink> implements SocialLinkService {
}
