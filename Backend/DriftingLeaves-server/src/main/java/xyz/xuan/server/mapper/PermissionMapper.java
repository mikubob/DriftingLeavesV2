package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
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
    List<String> selectPermissionKeysByUserId(@Param("userId") Long userId);
}
