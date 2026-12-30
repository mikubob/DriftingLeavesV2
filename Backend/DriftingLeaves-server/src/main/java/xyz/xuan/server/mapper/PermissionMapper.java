package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import xyz.xuan.pojo.entity.Permission;

import java.util.List;

/**
 * 操作权限映射
 */
public interface PermissionMapper extends BaseMapper<Permission> {

    /**
     * 查询启用账号的有效权限
     *
     * @param userId 用户 ID
     * @return 去重后的权限码列表
     */
    @Select("""
            SELECT DISTINCT p.permission_key
            FROM user_role ur
            JOIN `user` u ON u.id = ur.user_id AND u.status = 1
            JOIN `role` r ON r.id = ur.role_id AND r.status = 1
            JOIN role_permission rp ON rp.role_id = r.id
            JOIN permission p ON p.id = rp.permission_id AND p.status = 1
            WHERE ur.user_id = #{userId}
            """)
    List<String> selectPermissionKeysByUserId(@Param("userId") Long userId);
}
