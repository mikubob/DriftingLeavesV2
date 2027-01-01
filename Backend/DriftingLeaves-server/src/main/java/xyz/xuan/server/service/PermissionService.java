package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.PermissionDTO;
import xyz.xuan.pojo.dto.admin.PermissionQueryDTO;
import xyz.xuan.pojo.entity.Permission;
import xyz.xuan.pojo.vo.admin.PermissionVO;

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

    /**
     * 校验查看他人私密留言所需的后台入口和详情权限
     *
     * @param userId 读者或通知收件人 ID，游客为空
     * @return 是否可查看其他人的私密讨论
     */
    boolean canReadPrivateGuestbookMessages(Long userId);

    /**
     * 分页查询动作权限
     *
     * @param permissionQueryDTO 分页和权限筛选条件
     * @return 权限分页结果
     */
    PageResult<PermissionVO> getPermissionPage(PermissionQueryDTO permissionQueryDTO);

    /**
     * 查询权限详情
     *
     * @param permissionId 权限 ID
     * @return 权限详情
     * @throws BusinessException 权限不存在
     */
    PermissionVO getPermissionDetail(Long permissionId);

    /**
     * 新增默认启用的权限
     *
     * @param permissionDTO 权限资料
     * @return 新增权限的 ID
     * @throws BusinessException 所属菜单无效
     */
    Long addPermission(PermissionDTO permissionDTO);

    /**
     * 修改权限资料，保留启停状态
     *
     * @param permissionId  权限 ID
     * @param permissionDTO 权限资料
     * @throws BusinessException 权限不存在或所属菜单无效
     */
    void updatePermission(Long permissionId, PermissionDTO permissionDTO);

    /**
     * 启用或停用权限
     *
     * @param permissionId 权限 ID
     * @param status       1 启用，0 禁用
     * @throws BusinessException 权限不存在
     */
    void updatePermissionStatus(Long permissionId, Integer status);

    /**
     * 批量删除权限并清理对应的角色授权
     *
     * @param permissionIds 权限 ID 列表
     */
    void deletePermissions(List<Long> permissionIds);
}
