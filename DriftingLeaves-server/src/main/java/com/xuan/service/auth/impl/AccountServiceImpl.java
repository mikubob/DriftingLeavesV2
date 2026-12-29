package com.xuan.service.auth.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.annotation.OperationLog;
import com.xuan.config.properties.OAuthProperties;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.PasswordSetDTO;
import com.xuan.dto.ProfilePatchDTO;
import com.xuan.entity.subscription.BlogRssSubscription;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.mapper.subscription.SubscriptionMapper;
import com.xuan.mapper.system.OAuthMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.system.Grants;
import com.xuan.security.PasswordHasher;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.media.IFileService;
import com.xuan.service.system.IMenuService;
import com.xuan.utils.EmailUtil;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 管理账号资料、密码、邮箱和第三方身份绑定。
 */
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements IAccountService {

    private final PasswordHasher passwordHasher;
    private final OAuthProperties oAuthProperties;
    private final OAuthMapper oAuthMapper;
    private final IFileService fileService;
    private final UserMapper userMapper;
    private final SubscriptionMapper subscriptionMapper;
    private final ICaptchaService captchaService;
    private final IMenuService menuService;
    private final SaTokenAuthorization saTokenAuthorization;
    private final Clock databaseClock;

    @Override
    public AccountVO getCurrentAccount() {
        return getAccount(StpUtil.getLoginIdAsLong(), "blog".equals(StpUtil.getLoginDeviceType()));
    }

    @Override
    public AccountVO getAccount(long userId, boolean blog) {
        // 1. 后台恢复登录信息时也要检查入口权限，防止撤权后继续使用旧会话。
        Grants grants = saTokenAuthorization.getGrants(userId);
        if (!blog && !grants.getPermissions().containsKey(SecurityConst.ADMIN_ACCESS)) {
            throw new NotPermissionException(SecurityConst.ADMIN_ACCESS);
        }

        // 2. 读取最新资料，账号已停用或被删除就不再返回。
        SysUser user = userMapper.selectById(userId);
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
                .menus(blog ? List.of() : menuService.getGrantedMenuTree(userId, scopes.keySet()))
                .build();
    }

    /**
     * 仅输出本人资料，密码只返回是否已设置。
     *
     * @param user 当前登录账号的用户实体
     * @return 本人资料，仅标明是否设置密码，不返回密码哈希
     */
    private UserVO toUser(SysUser user) {
        UserVO profile = BeanUtil.copyProperties(user, UserVO.class);
        profile.setHasPassword(user.getPasswordHash() != null);
        return profile;
    }

    @Override
    public void sendAdminEmailCode(long userId, String email) {
        sendChangeCode(userId, email, false);
    }

    @Override
    public void sendProfileEmailCode(String email) {
        sendChangeCode(StpUtil.getLoginIdAsLong(), email, true);
    }

    /**
     * 核对目标和地址后按入口发码。
     *
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     * @param self 是否由本人在个人中心发起
     */
    private void sendChangeCode(long userId, String email, boolean self) {
        // 1. 先确认账号存在，并且填写的地址确实是新邮箱。
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getEmail)
                .eq(SysUser::getUserId, userId));
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        if (email.equals(EmailUtil.normalize(user.getEmail()))) {
            throw new IllegalArgumentException("请填写新邮箱");
        }

        // 2. 确认新地址没人用，再把换绑码发到新邮箱。
        checkEmailAvailable(email);
        captchaService.sendChangeCode(self, StpUtil.getLoginIdAsLong(), userId, email);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeAdminEmail(SysUser user, String email, String code) {
        changeEmail(user, email, code, false);
    }

    /**
     * 本人和后台分别验码，邮箱及订阅共用同一写入规则。
     *
     * @param user 修改前的账号
     * @param email 归一化的新邮箱
     * @param code 新邮箱收到的验证码
     * @param self 是否由本人在个人中心发起
     */
    private void changeEmail(SysUser user, String email, String code, boolean self) {
        // 1. 先统一邮箱格式。只改了大小写就直接返回，不用验证码。
        String previous = EmailUtil.normalize(user.getEmail());
        if (Objects.equals(previous, email)) {
            return;
        }

        // 2. 允许首次绑定，但已有邮箱不能直接清空。
        if (email == null) {
            throw new IllegalArgumentException("不能清空已绑定的邮箱");
        }

        // 3. 发码后邮箱可能已被占用，先重新检查，再核对换绑码。
        checkEmailAvailable(email);
        captchaService.checkChangeCode(self, StpUtil.getLoginIdAsLong(), user.getUserId(), email, code);

        // 4. 邮箱和旧订阅一起修改。数据库写入失败会回滚，但已用的验证码不会恢复。
        replaceEmail(user.getUserId(), previous, email);
    }

    /**
     * 发码和保存前都要检查邮箱。两人同时绑定同一地址时，由数据库唯一索引拦住重复写入。
     *
     * @param email 待绑定的归一化邮箱
     */
    private void checkEmailAvailable(String email) {
        if (userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getEmail, email))) {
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
        int changed = userMapper.update(new SysUser(), new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .isNull(previous == null, SysUser::getEmail)
                .eq(previous != null, SysUser::getEmail, previous)
                .set(SysUser::getEmail, email));
        if (changed == 0) {
            requireUser(userId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "邮箱已变更，请刷新");
        }
        if (previous != null) {
            // 2. 只退订这个账号旧邮箱的待确认和有效订阅。以后重新申请要再次验证。
            subscriptionMapper.update(new BlogRssSubscription(), new LambdaUpdateWrapper<BlogRssSubscription>()
                    .eq(BlogRssSubscription::getUserId, userId)
                    .eq(BlogRssSubscription::getEmail, previous)
                    .in(BlogRssSubscription::getStatus, 0, 1)
                    .set(BlogRssSubscription::getStatus, 2)
                    .set(BlogRssSubscription::getVerifiedAt, null)
                    .set(BlogRssSubscription::getUnsubscribeTime, LocalDateTime.now(databaseClock)));
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserVO updateProfile(ProfilePatchDTO profilePatchDTO) {
        // 1. 先检查提交范围和头像，避免表单有误就消耗验证码。
        boolean editProfile = profilePatchDTO.getNickname() != null
                || profilePatchDTO.hasIntro() || profilePatchDTO.hasAvatar();
        if (!profilePatchDTO.hasEmail() && (!editProfile || profilePatchDTO.getEmailCode() != null)) {
            throw new IllegalArgumentException("请提交资料，换绑码须随邮箱提交");
        }
        long userId = StpUtil.getLoginIdAsLong();
        SysUser user = requireUser(userId);
        if (profilePatchDTO.hasAvatar() && !Objects.equals(user.getAvatar(), profilePatchDTO.getAvatar())) {
            fileService.checkPublicImage(profilePatchDTO.getAvatar());
        }

        // 2. 地址变化时先核对原邮箱。并发换绑失败不能误退订其他地址。
        if (profilePatchDTO.hasEmail()) {
            changeEmail(user, profilePatchDTO.getEmail(), profilePatchDTO.getEmailCode(), true);
        }

        // 3. 显式清空与未提交分开处理。原值保存可能更新零行，最后统一复查账号。
        if (editProfile) {
            userMapper.update(new SysUser(), new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId)
                    .set(profilePatchDTO.getNickname() != null, SysUser::getNickname, profilePatchDTO.getNickname())
                    .set(profilePatchDTO.hasAvatar(), SysUser::getAvatar, profilePatchDTO.getAvatar())
                    .set(profilePatchDTO.hasIntro(), SysUser::getIntro, profilePatchDTO.getIntro()));
        }
        return toUser(requireUser(userId));
    }

    /**
     * 复查账号，防止把并发删除误当成原值保存。
     *
     * @param userId 账号 ID
     * @return 仍存在的账号
     */
    private SysUser requireUser(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return user;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void setPassword(PasswordSetDTO passwordSetDTO) {
        // 1. 只看这次登录的时间和方式，其他设备重新登录不能延长窗口。
        boolean platformLogin = checkRecentLogin();
        SysUser user = requireUser(StpUtil.getLoginIdAsLong());
        String currentPassword = passwordSetDTO.getCurrentPassword();
        if (user.getPasswordHash() == null) {
            if (currentPassword != null) {
                throw new IllegalArgumentException("首次设置请省略原密码");
            }
            if (!platformLogin) {
                throw AuthException.reauthRequired();
            }
        } else {
            verifyPassword(user, currentPassword);
        }

        // 2. 编码前沿用登录的字符和字节限制，不去除空白。
        savePassword(user, passwordHasher.hash(passwordSetDTO.getNewPassword()));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void clearPassword(String currentPassword) {
        // 1. 区分从未设置密码和原密码错误。
        checkRecentLogin();
        SysUser user = requireUser(StpUtil.getLoginIdAsLong());
        if (user.getPasswordHash() == null) {
            throw AuthException.passwordNotSet();
        }
        verifyPassword(user, currentPassword);

        // 2. 先写再检查，若最后一种方式被移除，密码和注销安排一起回滚。
        savePassword(user, null);
        checkRemainingMethods(user.getUserId());
    }

    /**
     * 原密码也要先核对长度，防止超长输入被截断。
     *
     * @param user 待修改的账号
     * @param currentPassword 原密码
     */
    private void verifyPassword(SysUser user, String currentPassword) {
        if (currentPassword == null) {
            throw new IllegalArgumentException("请提交原密码");
        }
        passwordHasher.validate(currentPassword);
        if (!passwordHasher.matches(currentPassword, user.getPasswordHash())) {
            throw AuthException.failed();
        }
    }

    /**
     * 只替换刚才验证过的密码，提交后注销本人全部会话。
     *
     * @param user 修改前的账号
     * @param passwordHash 新密码哈希，清除时为空
     */
    private void savePassword(SysUser user, String passwordHash) {
        // 1. 首次设置时要求原密码为空，修改或清除时只替换刚验证过的密码。
        String originalPasswordHash = user.getPasswordHash();
        int changed = userMapper.update(new SysUser(), new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, user.getUserId())
                .eq(SysUser::getStatus, 1)
                .isNull(originalPasswordHash == null, SysUser::getPasswordHash)
                .eq(originalPasswordHash != null, SysUser::getPasswordHash, originalPasswordHash)
                .set(SysUser::getPasswordHash, passwordHash));

        // 2. 已删除的账号返回 404。账号仍在但更新条件不符时，要求重新认证。
        if (changed == 0) {
            requireUser(user.getUserId());
            throw AuthException.reauthRequired();
        }

        // 3. 提交后再注销全部会话，回滚时仍可继续使用原会话。
        saTokenAuthorization.revokeAfterCommit(List.of(user.getUserId()));
    }

    @Override
    public SysUserOAuth findIdentity(String source, String uuid) {
        return oAuthMapper.selectOne(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getSource, source)
                .eq(SysUserOAuth::getUuid, uuid));
    }

    @Override
    public List<BindingVO> listBindings() {
        long userId = StpUtil.getLoginIdAsLong();
        return oAuthMapper.selectList(new LambdaQueryWrapper<SysUserOAuth>()
                        .select(SysUserOAuth::getSource, SysUserOAuth::getCreateTime)
                        .eq(SysUserOAuth::getUserId, userId)
                        .orderByAsc(SysUserOAuth::getSource))
                .stream()
                .map(binding -> new BindingVO(binding.getSource(), binding.getCreateTime()))
                .toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @OperationLog(value = OperationType.GRANT, target = "me:oauth", targetId = "#operatorId")
    public BindingVO bindPlatform(long userId, String source, String uuid) {
        // 1. 已占用的身份不能挪给另一账号。
        SysUserOAuth binding = findIdentity(source, uuid);
        if (binding != null) {
            return requireOwner(binding, userId);
        }

        // 2. 两个唯一键都可能冲突。读已提交下复查，只接受同人同身份。
        binding = SysUserOAuth.builder().userId(userId).source(source).uuid(uuid).build();
        try {
            oAuthMapper.insert(binding);
        } catch (DuplicateKeyException ex) {
            return requireOwner(findIdentity(source, uuid), userId);
        }

        // 3. 只有新增成功才更新账号时间。删号先提交时，绑定也要回滚。
        updateAccountTime(userId);
        return new BindingVO(source, binding.getCreateTime());
    }

    /**
     * 同一平台身份只能由原账号重复绑定。
     *
     * @param binding 按平台身份查到的记录
     * @param userId 本次申请账号
     * @return 已存在的本人绑定摘要
     */
    private BindingVO requireOwner(SysUserOAuth binding, long userId) {
        if (binding == null || binding.getUserId() != userId) {
            throw AuthException.bindingConflict();
        }
        return new BindingVO(binding.getSource(), binding.getCreateTime());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void unbindPlatform(String source) {
        // 1. 确认近期认证和平台后，按当前账号查找原绑定。
        checkRecentLogin();
        oAuthProperties.platform(source);
        long userId = StpUtil.getLoginIdAsLong();
        SysUserOAuth binding = oAuthMapper.selectOne(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getUserId, userId)
                .eq(SysUserOAuth::getSource, source));
        if (binding == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到绑定");
        }

        // 2. 只删原绑定。成功后再把登录方式变化记入账号更新时间。
        if (oAuthMapper.deleteById(binding.getOauthId()) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "绑定已解除");
        }
        updateAccountTime(userId);

        // 3. 在两项写入后检查剩余方式。此时并发清密若已提交，就不能再靠旧密码兜底。
        checkRemainingMethods(userId);
        saTokenAuthorization.revokeAfterCommit(List.of(userId));
    }

    /**
     * 绑定属于账号资料，新增或移除时同步维护本人资料的更新时间。
     *
     * @param userId 仍须启用的账号 ID
     */
    private void updateAccountTime(long userId) {
        LocalDateTime now = LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS);
        int changed = userMapper.update(new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .eq(SysUser::getStatus, 1)
                .set(SysUser::getUpdateTime, now));
        if (changed == 0 && !userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .eq(SysUser::getStatus, 1))) {
            throw AuthException.accountChanged();
        }
    }

    @Override
    public boolean checkRecentLogin() {
        SaTerminalInfo terminal = StpUtil.getTerminalInfo();
        long now = databaseClock.millis();
        if (terminal == null || terminal.getCreateTime() > now
                || now - terminal.getCreateTime() > Duration.ofMinutes(5).toMillis()) {
            throw AuthException.reauthRequired();
        }
        return Boolean.TRUE.equals(terminal.getExtra("platformLogin"));
    }

    /**
     * 在账号变更后复查剩余登录方式，不能用邮箱或停用平台兜底。
     *
     * @param userId 本人账号 ID
     */
    private void checkRemainingMethods(long userId) {
        if (userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .isNotNull(SysUser::getPasswordHash))) {
            return;
        }
        List<String> sources = oAuthProperties.enabledSources();
        if (sources.isEmpty() || !oAuthMapper.exists(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getUserId, userId)
                .in(SysUserOAuth::getSource, sources))) {
            throw AuthException.lastLoginMethod();
        }
    }
}
