package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Menu;
import com.xuan.mapper.MenuMapper;
import com.xuan.service.MenuService;
import org.springframework.stereotype.Service;

/**
 * 后台菜单服务实现
 */
@Service("menuService")
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu> implements MenuService {
}
