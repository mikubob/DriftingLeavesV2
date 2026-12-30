package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.OwnerProfile;
import xyz.xuan.mapper.OwnerProfileMapper;
import xyz.xuan.service.OwnerProfileService;
import org.springframework.stereotype.Service;

/**
 * 站长资料服务实现
 */
@Service("ownerProfileService")
public class OwnerProfileServiceImpl extends ServiceImpl<OwnerProfileMapper, OwnerProfile> implements OwnerProfileService {
}
