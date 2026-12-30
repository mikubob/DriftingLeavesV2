package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.IpBlock;
import com.xuan.mapper.IpBlockMapper;
import com.xuan.service.IpBlockService;
import org.springframework.stereotype.Service;

/**
 * IP 封禁规则服务实现
 */
@Service("ipBlockService")
public class IpBlockServiceImpl extends ServiceImpl<IpBlockMapper, IpBlock> implements IpBlockService {
}
