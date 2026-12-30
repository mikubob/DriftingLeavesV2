package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.OwnerProfile;
import xyz.xuan.server.mapper.OwnerProfileMapper;
import xyz.xuan.server.service.OwnerProfileService;
import org.springframework.stereotype.Service;

/**
 * 站长资料服务实现
 */
@Service("ownerProfileService")
public class OwnerProfileServiceImpl extends ServiceImpl<OwnerProfileMapper, OwnerProfile> implements OwnerProfileService {
}
