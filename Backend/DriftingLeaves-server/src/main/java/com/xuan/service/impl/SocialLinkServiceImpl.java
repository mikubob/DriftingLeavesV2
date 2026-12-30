package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.SocialLink;
import com.xuan.mapper.SocialLinkMapper;
import com.xuan.service.SocialLinkService;
import org.springframework.stereotype.Service;

/**
 * 社交链接服务实现
 */
@Service("socialLinkService")
public class SocialLinkServiceImpl extends ServiceImpl<SocialLinkMapper, SocialLink> implements SocialLinkService {
}
