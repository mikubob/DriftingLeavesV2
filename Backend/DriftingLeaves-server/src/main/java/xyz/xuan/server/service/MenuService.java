package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.MenuDTO;
import xyz.xuan.pojo.dto.admin.MenuQueryDTO;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;
import xyz.xuan.pojo.vo.admin.MenuVO;

import java.util.List;

/**
 * 后台菜单服务
 */
public interface MenuService extends IService<Menu> {

    /**
     * 查询用户的后台路由菜单
     *
     * @param userId 用户 ID
     * @return 指定用户可访问的路由菜单树
     */
    List<MenuRouteVO> getRouteTreeByUserId(Long userId);

    /**
     * 查询管理菜单树，包含隐藏和停用的菜单
     *
     * @param menuQueryDTO 菜单筛选条件
     * @return 符合条件的菜单及其上级目录
     */
    List<MenuRouteVO> getMenuTree(MenuQueryDTO menuQueryDTO);

    /**
     * 查询菜单详情
     *
     * @param menuId 菜单 ID
     * @return 菜单详情
     * @throws BusinessException 菜单不存在
     */
    MenuVO getMenuDetail(Long menuId);

    /**
     * 新增默认启用的菜单
     *
     * @param menuDTO 菜单资料
     * @return 新增菜单的 ID
     * @throws BusinessException 父菜单不存在
     */
    Long addMenu(MenuDTO menuDTO);

    /**
     * 修改菜单资料，保留启停状态
     *
     * @param menuId  菜单 ID
     * @param menuDTO 菜单资料
     * @throws BusinessException 菜单不存在或层级无效
     */
    void updateMenu(Long menuId, MenuDTO menuDTO);

    /**
     * 启用或停用菜单
     *
     * @param menuId    菜单 ID
     * @param isDisable 0 启用，1 禁用
     * @throws BusinessException 菜单不存在
     */
    void updateMenuStatus(Long menuId, Integer isDisable);

    /**
     * 删除菜单及其角色授权，要求菜单下没有子菜单和动作权限
     *
     * @param menuId 菜单 ID
     * @throws BusinessException 菜单仍有子菜单或所属权限
     */
    void deleteMenu(Long menuId);
}
