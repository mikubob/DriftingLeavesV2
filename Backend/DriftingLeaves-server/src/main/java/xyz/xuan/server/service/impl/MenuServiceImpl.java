package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;
import xyz.xuan.server.mapper.MenuMapper;
import xyz.xuan.server.service.MenuService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台菜单服务实现
 */
@Service("menuService")
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu> implements MenuService {

    /**
     * 将授权菜单按父子关系组装成路由树，保留隐藏的导航项
     *
     * @param userId 用户 ID
     * @return 当前用户可访问的路由菜单树
     */
    @Override
    public List<MenuRouteVO> getRouteTreeByUserId(Long userId) {
        List<Menu> authorizedMenus = baseMapper.selectAuthorizedMenusByUserId(userId);
        List<MenuRouteVO> routes = BeanUtil.copyToList(authorizedMenus, MenuRouteVO.class);
        Map<String, MenuRouteVO> routeById = new HashMap<>();
        for (MenuRouteVO route : routes) {
            routeById.put(route.getId(), route);
        }

        List<MenuRouteVO> rootRoutes = new ArrayList<>();
        for (MenuRouteVO route : routes) {
            if (route.getParentId() == null) {
                rootRoutes.add(route);
                continue;
            }
            // 父菜单停用或未授权时，整条分支不进入路由树
            MenuRouteVO parentRoute = routeById.get(route.getParentId());
            if (parentRoute != null) {
                parentRoute.getChildren().add(route);
            }
        }
        return rootRoutes;
    }
}
