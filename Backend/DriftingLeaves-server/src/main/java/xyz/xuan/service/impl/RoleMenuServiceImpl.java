package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.RoleMenu;
import xyz.xuan.mapper.RoleMenuMapper;
import xyz.xuan.service.RoleMenuService;
import org.springframework.stereotype.Service;

/**
 * 角色与后台菜单关联服务实现
 */
@Service("roleMenuService")
public class RoleMenuServiceImpl extends ServiceImpl<RoleMenuMapper, RoleMenu> implements RoleMenuService {
}
