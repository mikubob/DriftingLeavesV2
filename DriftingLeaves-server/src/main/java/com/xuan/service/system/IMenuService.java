package com.xuan.service.system;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.system.MenuCreateDTO;
import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.vo.system.MenuNodeVO;
import com.xuan.vo.system.MenuVO;

import java.util.List;
import java.util.Set;

/**
 * 后台菜单服务接口。
 */
public interface IMenuService extends IService<SysMenu> {

    /**
     * 查询后台维护用的菜单树或指定节点。
     *
     * @param id 菜单 ID，为空时查询整棵树
     * @return 包含隐藏和停用菜单的节点列表
     */
    List<MenuNodeVO> getMenuTree(Long id);

    /**
     * 查询后台账号可用的菜单树。
     *
     * @param userId 当前用户 ID
     * @param permissions 当前账号的有效权限码
     * @return 具有完整授权路径的菜单树
     */
    List<MenuNodeVO> grantedTree(Long userId, Set<String> permissions);

    /**
     * 新增菜单，不自动授权。
     *
     * @param createDTO 新增菜单参数
     * @return 新增的菜单
     */
    MenuVO addMenu(MenuCreateDTO createDTO);

    /**
     * 修改菜单资料及状态，保留菜单编码。
     *
     * @param menuId 菜单 ID
     * @param updateDTO 菜单资料
     * @return 修改后的菜单
     */
    MenuVO updateMenu(Long menuId, MenuUpdateDTO updateDTO);

    /**
     * 批量启停菜单。
     *
     * @param ids 菜单 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdateStatus(List<Long> ids, Integer status);

    /**
     * 保存同级菜单的完整顺序。
     *
     * @param parentId 父节点 ID，根级为空
     * @param ids 按目标顺序排列的全部同级菜单 ID
     */
    void batchUpdateSortOrder(Long parentId, List<Long> ids);

    /**
     * 删除叶子菜单及角色菜单关联。
     *
     * @param ids 菜单 ID 列表
     */
    void batchDeleteMenus(List<Long> ids);
}
