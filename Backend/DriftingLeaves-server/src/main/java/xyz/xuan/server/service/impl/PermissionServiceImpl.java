package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.PermissionDTO;
import xyz.xuan.pojo.dto.admin.PermissionQueryDTO;
import xyz.xuan.pojo.entity.Menu;
import xyz.xuan.pojo.entity.Permission;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.pojo.enums.StatusEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.admin.PermissionVO;
import xyz.xuan.server.mapper.MenuMapper;
import xyz.xuan.server.mapper.PermissionMapper;
import xyz.xuan.server.mapper.RolePermissionMapper;
import xyz.xuan.server.service.PermissionService;

import java.util.List;

/**
 * 操作权限服务实现
 */
@Service("permissionService")
@RequiredArgsConstructor
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, Permission> implements PermissionService {

    private final PermissionMapper permissionMapper;
    private final MenuMapper menuMapper;
    private final RolePermissionMapper rolePermissionMapper;

    /**
     * 合并用户各角色授予的有效权限
     *
     * @param userId 用户 ID
     * @return 去重后的权限码列表，账号停用时返回空列表
     */
    @Override
    public List<String> getPermissionKeysByUserId(Long userId) {
        return permissionMapper.selectPermissionKeysByUserId(userId);
    }

    /**
     * 校验查看他人私密留言所需的后台入口和详情权限
     *
     * @param userId 读者或通知收件人 ID，游客为空
     * @return 是否可查看其他人的私密讨论
     */
    @Override
    public boolean canReadPrivateGuestbookMessages(Long userId) {
        if (userId == null) {
            return false;
        }
        List<String> permissions = getPermissionKeysByUserId(userId);
        return permissions.contains(AuthConstants.ADMIN_ACCESS) && permissions.contains(AuthConstants.GUESTBOOK_DETAILS);
    }

    /**
     * 按所属菜单、启停状态和关键字筛选权限，按 ID 升序分页
     *
     * @param permissionQueryDTO 分页和权限筛选条件
     * @return 权限分页结果
     */
    @Override
    public PageResult<PermissionVO> getPermissionPage(PermissionQueryDTO permissionQueryDTO) {
        String keyword = permissionQueryDTO.getLikeKeyword();
        Long menuId = permissionQueryDTO.getMenuId();
        Integer status = permissionQueryDTO.getStatus();
        Page<Permission> page = new Page<>(permissionQueryDTO.getPageNum(), permissionQueryDTO.getPageSize());
        lambdaQuery()
                .eq(menuId != null, Permission::getMenuId, menuId)
                .eq(status != null, Permission::getStatus, status)
                .and(StrUtil.isNotEmpty(keyword), condition -> condition
                        .like(Permission::getPermissionKey, keyword)
                        .or()
                        .like(Permission::getPermissionDesc, keyword))
                .orderByAsc(Permission::getId)
                .page(page);
        List<PermissionVO> permissions = BeanUtil.copyToList(page.getRecords(), PermissionVO.class);
        return new PageResult<>(page.getTotal(), permissions);
    }

    /**
     * 按 ID 读取权限资料，包括已停用的权限
     *
     * @param permissionId 权限 ID
     * @return 权限详情
     * @throws BusinessException 权限不存在
     */
    @Override
    public PermissionVO getPermissionDetail(Long permissionId) {
        Permission permission = getById(permissionId);
        if (permission == null) {
            throw new BusinessException(404, MessageConstants.PERMISSION_NOT_FOUND);
        }
        return BeanUtil.copyProperties(permission, PermissionVO.class);
    }

    /**
     * 新增动作权限，默认启用且不授予任何角色
     *
     * @param permissionDTO 权限资料
     * @return 新增权限的 ID
     * @throws BusinessException 所属菜单无效
     */
    @Override
    public Long addPermission(PermissionDTO permissionDTO) {
        Permission permission = buildPermission(permissionDTO);
        permission.setStatus(StatusEnum.ENABLED.getCode());
        save(permission);
        return permission.getId();
    }

    /**
     * 更新权限的所属菜单、权限码和说明
     *
     * @param permissionId  权限 ID
     * @param permissionDTO 权限资料
     * @throws BusinessException 权限不存在或所属菜单无效
     */
    @Override
    public void updatePermission(Long permissionId, PermissionDTO permissionDTO) {
        Permission permission = buildPermission(permissionDTO);
        permission.setId(permissionId);
        boolean updated = updateById(permission);
        if (!updated) {
            throw new BusinessException(404, MessageConstants.PERMISSION_NOT_FOUND);
        }
    }

    /**
     * 检查所属菜单并提取可编辑的权限资料
     *
     * @param permissionDTO 权限资料
     * @return 待保存的权限
     * @throws BusinessException 所属菜单不存在或已停用
     */
    private Permission buildPermission(PermissionDTO permissionDTO) {
        Permission permission = BeanUtil.copyProperties(permissionDTO, Permission.class);
        Menu menu = menuMapper.selectById(permission.getMenuId());
        if (menu == null || menu.getIsDisable() == YesNoEnum.YES.getCode()) {
            throw new BusinessException(409, "所属菜单无效");
        }
        permission.setPermissionKey(permission.getPermissionKey().strip());
        permission.setPermissionDesc(permission.getPermissionDesc().strip());
        return permission;
    }

    /**
     * 更新动作权限的启停状态
     *
     * @param permissionId 权限 ID
     * @param status       1 启用，0 禁用
     * @throws BusinessException 权限不存在
     */
    @Override
    public void updatePermissionStatus(Long permissionId, Integer status) {
        Permission permission = Permission.builder()
                .id(permissionId)
                .status(status)
                .build();
        boolean updated = updateById(permission);
        if (!updated) {
            throw new BusinessException(404, MessageConstants.PERMISSION_NOT_FOUND);
        }
    }

    /**
     * 批量删除权限及关联授权，忽略不存在的权限
     *
     * @param permissionIds 权限 ID 列表
     */
    @Override
    @Transactional
    public void deletePermissions(List<Long> permissionIds) {
        List<Long> existingIds = lambdaQuery()
                .select(Permission::getId)
                .in(Permission::getId, permissionIds)
                .list()
                .stream()
                .map(Permission::getId)
                .toList();
        if (existingIds.isEmpty()) {
            return;
        }
        LambdaQueryWrapper<RolePermission> rolePermissionQuery = Wrappers.<RolePermission>lambdaQuery()
                .in(RolePermission::getPermissionId, existingIds);
        rolePermissionMapper.delete(rolePermissionQuery);
        removeByIds(existingIds);
    }
}
