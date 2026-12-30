package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Role;
import xyz.xuan.server.mapper.RoleMapper;
import xyz.xuan.server.service.RoleService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 角色服务实现
 */
@Service("roleService")
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {

    /**
     * 查询当前账号已启用的角色
     *
     * @param userId 用户 ID
     * @return 角色标识列表，账号停用时返回空列表
     */
    @Override
    public List<String> getRoleKeysByUserId(Long userId) {
        return baseMapper.selectRoleKeysByUserId(userId);
    }
}
