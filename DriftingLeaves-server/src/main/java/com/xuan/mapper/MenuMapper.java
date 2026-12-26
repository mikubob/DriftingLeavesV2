package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.SysMenu;
import com.xuan.vo.system.MenuNodeVO;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 后台菜单 Mapper。
 */
@Mapper
public interface MenuMapper extends BaseMapper<SysMenu> {

    /**
     * 查询维护用的菜单，保留停用节点和关联的权限码。
     *
     * @param id 菜单 ID，为空时查询全部
     * @return 按排序值和菜单 ID 升序排列的节点
     */
    List<MenuNodeVO> listMenus(@Param("id") Long id);

    /**
     * 写入前按主键顺序读取最新的父子关系，供菜单维护和角色授权校验父链与权限引用。
     *
     * @return 以菜单 ID 为键的节点结构
     */
    @MapKey("menuId")
    Map<Long, SysMenu> selectStructureForUpdate();

    /**
     * 按主键顺序锁定待启停、删除或用作排序父级的菜单。
     *
     * @param ids 菜单 ID 列表
     * @return 实际存在的菜单 ID
     */
    List<Long> selectIdsForUpdate(@Param("ids") List<Long> ids);

    /**
     * 锁定指定父级下的所有直接子节点，包含隐藏和停用项。
     *
     * @param parentId 父节点 ID，根级为空
     * @return 同级菜单 ID 列表
     */
    List<Long> selectSiblingIdsForUpdate(@Param("parentId") Long parentId);

    /**
     * 删除前核对是否仍有子菜单。
     *
     * @param ids 待删除的菜单 ID 列表
     * @return 任一直接子节点的 ID，无子节点时为空
     */
    Long selectChildForUpdate(@Param("ids") List<Long> ids);

    /**
     * 按提交顺序从 0 开始更新同级菜单排序值。
     *
     * @param ids 已核对的同级菜单 ID 列表
     */
    void updateOrder(@Param("ids") List<Long> ids);

    /**
     * 查询账号通过启用角色获得的菜单节点。
     *
     * @param userId 当前用户 ID
     * @return 按排序值和菜单 ID 升序排列的节点
     */
    List<MenuNodeVO> listGrantedMenus(@Param("userId") Long userId);

    /**
     * 删除权限前检查菜单引用，包含隐藏和停用的节点。
     *
     * @param ids 待删除的权限 ID 列表
     * @return 一个仍引用所选权限的菜单 ID，无引用时为空
     */
    Long selectReferenceForUpdate(@Param("ids") List<Long> ids);
}
