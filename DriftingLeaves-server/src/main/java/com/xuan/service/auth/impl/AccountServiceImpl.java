package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.auth.EmailCodeDTO;
import com.xuan.entity.BlogRssSubscription;
import com.xuan.entity.SysUser;
import com.xuan.mapper.SubscriptionMapper;
import com.xuan.mapper.UserMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.Grants;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.system.IMenuService;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 查询当前账号资料和授权，处理后台换绑邮箱。
 */
@Service
@RequiredArgsConstructor
public class AccountServiceImpl extends ServiceImpl<UserMapper, SysUser> implements IAccountService {

    private final SubscriptionMapper subscriptionMapper;
    private final ICaptchaService captchaService;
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
        // 1. 后台恢复登录信息时也要检查入口权限，防止撤权后继续使用旧会话。
        Grants grants = grantCache.get(userId);
        if (!blog && !grants.getPermissions().containsKey(SecurityConst.ADMIN_ACCESS)) {
            throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
        }

        // 2. 读取最新资料，账号已停用或被删除就不再返回。
        SysUser user = getById(userId);
        if (!grants.isEnabled() || user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new NotPermissionException("account:enabled");
        }

        // 3. 每项权限单独返回数据范围。只有后台需要菜单，博客端返回空列表。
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

    /**
     * 向目标账号的新邮箱发送后台换绑码。
     *
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     */
    @Override
    public void adminEmailCode(long userId, String email) {
        // 1. 先确认账号存在，并且填写的地址确实是新邮箱。
        SysUser user = baseMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getEmail).eq(SysUser::getUserId, userId));
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        if (email.equals(EmailCodeDTO.normalize(user.getEmail()))) {
            throw new IllegalArgumentException("请填写新邮箱");
        }

        // 2. 确认新地址没人用，再把换绑码发到新邮箱。
        checkAvailable(email);
        captchaService.sendAdminChangeCode(StpUtil.getLoginIdAsLong(), userId, email);
    }

    /**
     * 核对后台换绑码，在账号写事务内更换邮箱并终止旧订阅。
     *
     * @param user 已锁定的目标账号
     * @param email 归一化的新邮箱
     * @param code 后台换绑码
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeAdminEmail(SysUser user, String email, String code) {
        // 1. 先统一邮箱格式。只改了大小写就直接返回，不用验证码。
        String previous = EmailCodeDTO.normalize(user.getEmail());
        if (Objects.equals(previous, email)) {
            return;
        }

        // 2. 允许首次绑定，但已有邮箱不能直接清空。
        if (email == null) {
            throw new IllegalArgumentException("不能清空已绑定的邮箱");
        }

        // 3. 发码后邮箱可能已被占用，先重新检查，再核对换绑码。
        checkAvailable(email);
        captchaService.checkAdminChangeCode(StpUtil.getLoginIdAsLong(), user.getUserId(), email, code);

        // 4. 邮箱和旧订阅一起修改。数据库写入失败会回滚，但已用的验证码不会恢复。
        replaceEmail(user.getUserId(), previous, email);
    }

    /**
     * 发码和保存前都要检查邮箱。两人同时绑定同一地址时，由数据库唯一索引拦住重复写入。
     *
     * @param email 待绑定的归一化邮箱
     */
    private void checkAvailable(String email) {
        if (baseMapper.exists(new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email))) {
            throw new DuplicateKeyException("uk_user_email");
        }
    }

    /**
     * 仅终止当前账号旧邮箱的待验证和有效订阅，保留退订历史。
     *
     * @param userId 目标账号 ID
     * @param previous 原邮箱，首次绑定时为空
     * @param email 已验证的新邮箱
     */
    private void replaceEmail(Long userId, String previous, String email) {
        // 1. 先保存新邮箱。首次绑定没有旧邮箱，也就没有旧订阅要处理。
        baseMapper.update(SysUser.builder().email(email).build(),
                new LambdaUpdateWrapper<SysUser>().eq(SysUser::getUserId, userId));
        if (previous != null) {
            // 2. 只退订这个账号旧邮箱的待确认和有效订阅。以后重新申请要再次验证。
            subscriptionMapper.update(new BlogRssSubscription(), new LambdaUpdateWrapper<BlogRssSubscription>()
                    .eq(BlogRssSubscription::getUserId, userId)
                    .eq(BlogRssSubscription::getEmail, previous)
                    .in(BlogRssSubscription::getStatus, 0, 1)
                    .set(BlogRssSubscription::getStatus, 2)
                    .set(BlogRssSubscription::getVerifiedAt, null)
                    .set(BlogRssSubscription::getUnsubscribeTime, LocalDateTime.now(clock)));
        }
    }
}
