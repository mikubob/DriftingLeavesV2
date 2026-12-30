package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;

import java.util.List;

/**
 * 后台菜单服务
 */
public interface MenuService extends IService<Menu> {

    /**
     * 查询用户的后台路由菜单
     *
     * @param userId 用户 ID
     * @return 当前用户可访问的路由菜单树
     */
    List<MenuRouteVO> getRouteTreeByUserId(Long userId);
}
