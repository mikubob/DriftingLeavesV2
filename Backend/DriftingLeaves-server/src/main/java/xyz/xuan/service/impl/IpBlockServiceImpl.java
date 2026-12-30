package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.IpBlock;
import xyz.xuan.mapper.IpBlockMapper;
import xyz.xuan.service.IpBlockService;
import org.springframework.stereotype.Service;

/**
 * IP 封禁规则服务实现
 */
@Service("ipBlockService")
public class IpBlockServiceImpl extends ServiceImpl<IpBlockMapper, IpBlock> implements IpBlockService {
}
