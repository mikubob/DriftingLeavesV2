package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.entity.Role;

import java.util.List;

/**
 * 角色映射
 */
public interface RoleMapper extends BaseMapper<Role> {

    /**
     * 查询启用账号的已启用角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表
     */
    List<String> selectRoleKeysByUserId(@Param("userId") Long userId);
}
