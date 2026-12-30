package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.UserRole;
import com.xuan.mapper.UserRoleMapper;
import com.xuan.service.UserRoleService;
import org.springframework.stereotype.Service;

/**
 * 用户与角色关联服务实现
 */
@Service("userRoleService")
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {
}
