package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysMenu;
import com.xuan.vo.system.MenuNodeVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 后台菜单 Mapper。
 */
@Mapper
public interface MenuMapper extends BaseMapper<SysMenu> {

    /**
     * 查询维护用的菜单，保留停用节点和关联的权限码。
     *
     * @param menuId 菜单 ID，为空时查询全部
     * @return 按排序值和菜单 ID 升序排列的节点
     */
    List<MenuNodeVO> listMenus(@Param("menuId") Long menuId);

    /**
     * 维护菜单和分配角色时，按菜单 ID 查找父节点并核对权限引用。
     *
     * @return 包含隐藏和停用节点的菜单结构
     */
    default Map<Long, SysMenu> selectMenuStructure() {
        return selectList(new LambdaQueryWrapper<SysMenu>()
                .select(SysMenu::getMenuId, SysMenu::getParentId, SysMenu::getMenuType,
                        SysMenu::getPermissionId, SysMenu::getStatus))
                .stream().collect(Collectors.toMap(SysMenu::getMenuId, Function.identity()));
    }

    /**
     * 按提交顺序从 0 开始更新同级菜单排序值。
     *
     * @param menuIds 已核对的同级菜单 ID 列表
     */
    void updateMenuOrder(@Param("menuIds") List<Long> menuIds);

    /**
     * 查询账号通过启用角色获得的菜单节点。
     *
     * @param userId 当前用户 ID
     * @return 按排序值和菜单 ID 升序排列的节点
     */
    List<MenuNodeVO> listGrantedMenus(@Param("userId") Long userId);
}
