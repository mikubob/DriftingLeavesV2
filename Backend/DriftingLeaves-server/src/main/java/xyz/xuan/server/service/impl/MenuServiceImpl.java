package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.server.mapper.MenuMapper;
import xyz.xuan.server.service.MenuService;
import org.springframework.stereotype.Service;

/**
 * 后台菜单服务实现
 */
@Service("menuService")
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu> implements MenuService {
}
