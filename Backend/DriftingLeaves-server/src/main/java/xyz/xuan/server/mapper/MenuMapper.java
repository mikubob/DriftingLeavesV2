package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.entity.Menu;

import java.util.List;

/**
 * 后台菜单映射
 */
public interface MenuMapper extends BaseMapper<Menu> {

    /**
     * 查询用户通过启用角色获得的菜单
     *
     * @param userId 用户 ID
     * @return 按显示顺序和菜单 ID 升序排列的菜单列表
     */
    List<Menu> selectAuthorizedMenusByUserId(@Param("userId") Long userId);

    /**
     * 保存菜单关联时确认目标存在，避免事务提交前被删除
     *
     * @param menuId 被引用的菜单 ID
     * @return 菜单 ID 和禁用状态，菜单不存在时为空
     */
    Menu selectMenuForShare(@Param("menuId") Long menuId);
}
