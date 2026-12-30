package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.OwnerProfile;
import com.xuan.mapper.OwnerProfileMapper;
import com.xuan.service.OwnerProfileService;
import org.springframework.stereotype.Service;

/**
 * 站长资料服务实现
 */
@Service("ownerProfileService")
public class OwnerProfileServiceImpl extends ServiceImpl<OwnerProfileMapper, OwnerProfile> implements OwnerProfileService {
}
