package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.entity.UserRole;

import java.util.List;

/**
 * 用户与角色关联服务
 */
public interface UserRoleService extends IService<UserRole> {

    /**
     * 查询用户已关联的全部角色
     *
     * @param userId 用户 ID
     * @return 角色 ID 列表，包含停用角色
     */
    List<Long> getRoleIdsByUserId(Long userId);

    /**
     * 按完整角色列表分配或撤销用户角色
     *
     * @param userId  用户 ID
     * @param roleIds 最终保留的角色 ID 列表
     * @throws BusinessException 用户或角色不存在，或本人将失去后台管理权限
     */
    void setUserRoles(Long userId, List<Long> roleIds);
}
