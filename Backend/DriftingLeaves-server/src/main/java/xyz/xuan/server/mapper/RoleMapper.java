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
     * 查询用户的有效角色标识
     *
     * @param userId 用户 ID
     * @return 已启用的角色标识，账号停用时返回空列表
     */
    List<String> selectRoleKeysByUserId(@Param("userId") Long userId);
}
