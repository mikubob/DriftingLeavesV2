package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.RoleMenu;
import com.xuan.mapper.RoleMenuMapper;
import com.xuan.service.RoleMenuService;
import org.springframework.stereotype.Service;

/**
 * 角色与后台菜单关联服务实现
 */
@Service("roleMenuService")
public class RoleMenuServiceImpl extends ServiceImpl<RoleMenuMapper, RoleMenu> implements RoleMenuService {
}
