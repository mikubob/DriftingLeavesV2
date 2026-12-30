package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Role;
import xyz.xuan.mapper.RoleMapper;
import xyz.xuan.service.RoleService;
import org.springframework.stereotype.Service;

/**
 * 角色服务实现
 */
@Service("roleService")
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {
}
