package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.Permission;

import java.util.List;

/**
 * 操作权限服务
 */
public interface PermissionService extends IService<Permission> {

    /**
     * 查询启用账号的有效权限
     *
     * @param userId 用户 ID
     * @return 去重后的权限码列表
     */
    List<String> getPermissionKeysByUserId(Long userId);
}
