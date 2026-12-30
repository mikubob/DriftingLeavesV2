package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Role;
import com.xuan.mapper.RoleMapper;
import com.xuan.service.RoleService;
import org.springframework.stereotype.Service;

/**
 * 角色服务实现
 */
@Service("roleService")
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {
}
