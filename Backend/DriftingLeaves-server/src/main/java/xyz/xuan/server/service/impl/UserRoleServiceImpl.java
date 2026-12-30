package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.server.mapper.UserRoleMapper;
import xyz.xuan.server.service.UserRoleService;
import org.springframework.stereotype.Service;

/**
 * 用户与角色关联服务实现
 */
@Service("userRoleService")
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {
}
