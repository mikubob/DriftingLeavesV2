package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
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
    @Select("""
            SELECT r.role_key
            FROM user_role ur
            JOIN `user` u ON u.id = ur.user_id AND u.status = 1
            JOIN `role` r ON r.id = ur.role_id AND r.status = 1
            WHERE ur.user_id = #{userId}
            """)
    List<String> selectRoleKeysByUserId(@Param("userId") Long userId);
}
