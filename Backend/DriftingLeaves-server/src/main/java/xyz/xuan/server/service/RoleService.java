package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.Role;

import java.util.List;

/**
 * 角色服务
 */
public interface RoleService extends IService<Role> {

    /**
     * 查询启用账号的已启用角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表
     */
    List<String> getRoleKeysByUserId(Long userId);
}
