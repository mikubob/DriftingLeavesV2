package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.entity.SysUser;
import com.xuan.mapper.UserMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.Grants;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.system.IMenuService;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 本人账号服务实现类。
 */
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements IAccountService {

    private final UserMapper userMapper;
    private final IMenuService menuService;
    private final SaTokenGrantCache grantCache;
    private final Clock clock;

    /**
     * 读取当前会话的账号资料和授权。
     *
     * @return 当前账号信息
     */
    @Override
    public AccountVO current() {
        return account(StpUtil.getLoginIdAsLong(), "blog".equals(StpUtil.getLoginDeviceType()));
    }

    /**
     * 按当前入口组装账号信息。
     *
     * @param userId 已认证的用户 ID
     * @param blog 是否从博客登录
     * @return 本人资料、有效角色、权限范围和菜单
     */
    @Override
    public AccountVO account(long userId, boolean blog) {
        // 1. 复用本次请求的授权。后台用户失去入口权限后不能继续恢复管理身份。
        Grants grants = grantCache.get(userId);
        if (!blog && !grants.getPermissions().containsKey(SecurityConst.ADMIN_ACCESS)) {
            throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
        }
        SysUser user = userMapper.selectById(userId);
        if (!grants.isEnabled() || user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new NotPermissionException("account:enabled");
        }

        // 2. 每项操作使用各自的授权范围，菜单仅用于展示，不补充操作权限。
        Map<String, String> scopes = new TreeMap<>();
        grants.getPermissions().forEach((code, scope) -> scopes.put(code, scope.name()));
        return AccountVO.builder()
                .user(toUser(user))
                .roleCodes(grants.getRoles())
                .permissionCodes(List.copyOf(scopes.keySet()))
                .dataScopes(scopes)
                .menus(blog ? List.of() : menuService.grantedTree(userId, scopes.keySet()))
                .build();
    }

    /**
     * 仅输出本人资料，数据库时间按配置的时区转为 UTC。
     *
     * @param user 当前登录账号的用户实体
     * @return 本人资料，仅标明是否设置密码，不返回密码哈希
     */
    private UserVO toUser(SysUser user) {
        return UserVO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .avatar(user.getAvatar())
                .intro(user.getIntro())
                .status(user.getStatus())
                .hasPassword(user.getPasswordHash() != null)
                .lastLoginTime(instant(user.getLastLoginTime()))
                .createTime(instant(user.getCreateTime()))
                .updateTime(instant(user.getUpdateTime()))
                .build();
    }

    /**
     * 数据库时间按连接时区还原为时间点。
     *
     * @param time 数据库中的本地日期时间
     * @return 对应的时间点，未记录时间时为空
     */
    private Instant instant(LocalDateTime time) {
        return time == null ? null : time.atZone(clock.getZone()).toInstant();
    }
}
