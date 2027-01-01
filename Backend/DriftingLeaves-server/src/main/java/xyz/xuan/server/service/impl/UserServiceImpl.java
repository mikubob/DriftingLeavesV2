package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ReUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.dto.admin.UserCreateDTO;
import xyz.xuan.pojo.dto.admin.UserDTO;
import xyz.xuan.pojo.dto.admin.UserQueryDTO;
import xyz.xuan.pojo.dto.blog.EmailVerificationDTO;
import xyz.xuan.pojo.dto.blog.ResetPasswordDTO;
import xyz.xuan.pojo.dto.blog.UserProfileDTO;
import xyz.xuan.pojo.dto.blog.UserRegisterDTO;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.entity.Role;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.pojo.enums.EmailCodePurpose;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.pojo.enums.ResultEnum;
import xyz.xuan.pojo.enums.StatusEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.pojo.vo.admin.UserDetailVO;
import xyz.xuan.pojo.vo.admin.UserVO;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.mapper.UserOauthMapper;
import xyz.xuan.server.properties.UserOauthProperties;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.ArticleLikeService;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.FriendLinkService;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.RoleService;
import xyz.xuan.server.service.SubscriptionService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;
import xyz.xuan.server.service.VerificationService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 用户服务实现
 */
@Service("userService")
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final LoginLogService loginLogService;
    private final UserOauthMapper userOauthMapper;
    private final UserOauthProperties userOauthProperties;
    private final WebsiteProperties websiteProperties;
    private final Clock clock;
    private final FileRecordService fileRecordService;
    private final UserRoleService userRoleService;
    private final RoleService roleService;
    private final VerificationService verificationService;
    private final ArticleLikeService articleLikeService;
    private final SubscriptionService subscriptionService;
    private final FriendLinkService friendLinkService;
    private final PageViewService pageViewService;

    /**
     * 使用本站密码登录，后台登录另需入口权限。
     * 认证失败仍保留日志，最近登录信息仅在成功时更新。
     *
     * @param passwordLoginDTO 登录账号和密码
     * @param loginEntry       登录入口
     * @return 登录令牌及剩余有效时间
     * @throws BusinessException 账号或密码错误、账号停用或无后台访问权限
     */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public LoginTokenVO loginWithPassword(PasswordLoginDTO passwordLoginDTO, LoginEntryEnum loginEntry) {
        StpLogic stpLogic = SaManager.getStpLogic(loginEntry.getLoginType());
        String account = passwordLoginDTO.getAccount();
        LoginMethodEnum loginMethod = LoginMethodEnum.USERNAME;
        LambdaQueryChainWrapper<User> userQuery = lambdaQuery()
                .select(User::getId, User::getPasswordHash, User::getStatus);
        if (account.contains("@")) {
            loginMethod = LoginMethodEnum.EMAIL;
            userQuery.eq(User::getEmail, account)
                    .isNotNull(User::getEmailVerifiedTime);
        } else {
            userQuery.eq(User::getUsername, account);
        }
        User user = userQuery.one();

        LoginLog loginLog = loginLogService.createLoginLog(loginEntry, loginMethod);
        if (user == null) {
            throw recordLoginFailure(loginLog, 401, MessageConstants.INVALID_CREDENTIALS);
        }
        loginLog.setUserId(user.getId());
        String passwordHash = user.getPasswordHash();
        if (passwordHash == null) {
            throw recordLoginFailure(loginLog, 401, MessageConstants.INVALID_CREDENTIALS);
        }
        boolean passwordMatches = passwordEncoder.matches(passwordLoginDTO.getPassword(), passwordHash);
        if (!passwordMatches) {
            throw recordLoginFailure(loginLog, 401, MessageConstants.INVALID_CREDENTIALS);
        }
        if (user.getStatus() != StatusEnum.ENABLED.getCode()) {
            throw recordLoginFailure(loginLog, 403, MessageConstants.ACCOUNT_DISABLED);
        }
        boolean confirmIdentity = false;
        if (loginEntry == LoginEntryEnum.ADMIN) {
            boolean hasAdminAccess = stpLogic.hasPermission(user.getId(), AuthConstants.ADMIN_ACCESS);
            if (!hasAdminAccess) {
                throw recordLoginFailure(loginLog, 403, "无后台访问权限");
            }
        } else {
            Long currentUserId = Convert.toLong(stpLogic.getLoginIdDefaultNull());
            if (currentUserId != null) {
                confirmIdentity = currentUserId.equals(user.getId());
                if (!confirmIdentity) {
                    throw recordLoginFailure(loginLog, 401, "请使用当前账号重新登录");
                }
            }
        }

        return completeLogin(user, loginLog, stpLogic, confirmIdentity, passwordHash);
    }

    /**
     * 更新最近登录信息，记录成功结果，仅为本人重新登录的新令牌开启安全验证
     *
     * @param user            登录用户
     * @param loginLog        登录信息
     * @param stpLogic        当前端会话管理对象
     * @param confirmIdentity 是否重新确认本人身份
     * @param passwordHash    本次核验的密码哈希，第三方登录为空
     * @return 本次登录令牌
     */
    private LoginTokenVO completeLogin(User user, LoginLog loginLog, StpLogic stpLogic,
                                       boolean confirmIdentity, String passwordHash) {
        // 密码核验期间账号可能被停用或重置密码
        boolean updated = lambdaUpdate()
                .eq(User::getId, user.getId())
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .eq(passwordHash != null, User::getPasswordHash, passwordHash)
                .set(User::getLastLoginTime, loginLog.getLoginTime())
                .set(User::getLastLoginIp, loginLog.getIpAddress())
                .set(User::getLastLoginLocation, loginLog.getRegion())
                .update();
        if (!updated) {
            throw recordLoginFailure(loginLog, 401, "登录凭据已失效");
        }
        loginLog.setSuccess(ResultEnum.SUCCESS.getCode());
        loginLogService.save(loginLog);

        stpLogic.login(user.getId());
        if (confirmIdentity) {
            stpLogic.openSafe(300);
        }
        return new LoginTokenVO(stpLogic.getTokenValue(), stpLogic.getTokenTimeout());
    }

    /**
     * 记录登录失败原因，返回对应的业务异常
     *
     * @param loginLog      登录日志
     * @param statusCode    响应状态码
     * @param failureReason 返回给用户的失败原因
     * @return 登录失败的业务异常
     */
    private BusinessException recordLoginFailure(LoginLog loginLog, int statusCode, String failureReason) {
        loginLog.setSuccess(ResultEnum.FAILURE.getCode());
        loginLog.setFailureReason(failureReason);
        loginLogService.save(loginLog);
        return new BusinessException(statusCode, failureReason);
    }

    /**
     * 查询当前用户的资料、第三方绑定和有效授权
     *
     * @param stpLogic 当前端的会话管理对象
     * @return 用户资料、已绑定平台、角色和权限
     * @throws BusinessException 用户不存在或账号已停用
     */
    @Override
    public UserProfileVO getCurrentUserProfile(StpLogic stpLogic) {
        Long userId = stpLogic.getLoginIdAsLong();
        User user = getById(userId);
        if (user == null || user.getStatus() != StatusEnum.ENABLED.getCode()) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }

        UserProfileVO userProfile = BeanUtil.copyProperties(user, UserProfileVO.class, "avatar");
        if (user.getPasswordHash() != null) {
            userProfile.setHasPassword(YesNoEnum.YES.getCode());
        }
        userProfile.setAvatar(fileRecordService.getImageUrl(user.getAvatar()));
        List<OauthSource> sources = userOauthMapper.selectList(Wrappers.<UserOauth>lambdaQuery()
                        .select(UserOauth::getSource)
                        .eq(UserOauth::getUserId, userId))
                .stream()
                .map(UserOauth::getSource)
                .toList();
        userProfile.setSources(sources);
        userProfile.setRoles(stpLogic.getRoleList());
        userProfile.setPermissions(stpLogic.getPermissionList());
        return userProfile;
    }

    /**
     * 在同一事务内登记图片并更新本人头像，保留旧文件
     *
     * @param file 头像图片
     * @return 新头像签名地址
     * @throws BusinessException 图片无效、上传失败或账号已失效
     */
    @Override
    @Transactional
    public UserAvatarVO updateCurrentUserAvatar(MultipartFile file) {
        Long userId = StpUtil.getLoginIdAsLong();
        boolean accountEnabled = lambdaQuery()
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .exists();
        if (!accountEnabled) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }

        ImageUploadVO image = fileRecordService.uploadImage(file, UploadEnum.USER_AVATAR, userId, userId);
        // 上传期间账号可能被停用或删除
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .set(User::getAvatar, image.getKey())
                .update();
        if (!updated) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        return new UserAvatarVO(image.getUrl());
    }

    /**
     * 校验注册验证码，在同一事务中创建账号并仅关联启用的普通用户角色
     *
     * @param userRegisterDTO 博客注册资料和验证码
     * @return 新用户 ID
     * @throws BusinessException 验证码无效或普通用户角色不可用
     */
    @Override
    @Transactional
    public Long registerUser(UserRegisterDTO userRegisterDTO) {
        verificationService.verifyEmailCode(userRegisterDTO, EmailCodePurpose.REGISTER);
        User user = BeanUtil.copyProperties(userRegisterDTO, User.class);
        user.setNickname(user.getNickname().strip());
        user.setPasswordHash(passwordEncoder.encode(userRegisterDTO.getPassword()));
        user.setStatus(StatusEnum.ENABLED.getCode());
        user.setEmailVerifiedTime(LocalDateTime.now(clock));
        return registerRegularUser(user, false);
    }

    /**
     * 创建账号并仅分配启用的普通用户角色
     *
     * @param user              新账号
     * @param renameOnDuplicate 第三方首次登录重名时是否生成新用户名
     * @return 新用户 ID
     */
    private Long registerRegularUser(User user, boolean renameOnDuplicate) {
        Role role = roleService.lambdaQuery()
                .select(Role::getId)
                .eq(Role::getRoleKey, "USER")
                .eq(Role::getStatus, StatusEnum.ENABLED.getCode())
                .one();
        if (role == null) {
            throw new BusinessException(409, "普通用户角色不可用");
        }
        try {
            save(user);
        } catch (DuplicateKeyException exception) {
            if (!renameOnDuplicate) {
                throw exception;
            }
            user.setUsername("user_" + IdUtil.randomUUID());
            save(user);
        }
        UserRole userRole = UserRole.builder()
                .userId(user.getId())
                .roleId(role.getId())
                .build();
        userRoleService.save(userRole);
        return user.getId();
    }

    /**
     * 仅允许通过当前已验证邮箱找回密码，成功后注销全部会话
     *
     * @param resetPasswordDTO 找回密码的邮箱、验证码和新密码
     * @throws BusinessException 邮箱或验证码无效
     */
    @Override
    public void resetPassword(ResetPasswordDTO resetPasswordDTO) {
        verificationService.verifyEmailCode(resetPasswordDTO, EmailCodePurpose.RESET_PASSWORD);
        String email = resetPasswordDTO.getEmail();
        User user = lambdaQuery()
                .select(User::getId)
                .eq(User::getEmail, email)
                .isNotNull(User::getEmailVerifiedTime)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .one();
        if (user == null) {
            throw new BusinessException(400, "邮箱未验证或账号不可用");
        }

        String passwordHash = passwordEncoder.encode(resetPasswordDTO.getNewPassword());
        boolean updated = lambdaUpdate()
                .eq(User::getId, user.getId())
                .eq(User::getEmail, email)
                .isNotNull(User::getEmailVerifiedTime)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .set(User::getPasswordHash, passwordHash)
                .update();
        if (!updated) {
            throw new BusinessException(400, "邮箱未验证或账号不可用");
        }
        logoutUser(user.getId());
    }

    /**
     * 仅更新本人昵称和简介，允许清空简介
     *
     * @param userProfileDTO 公开资料
     * @throws BusinessException 账号已失效
     */
    @Override
    public void updateCurrentUserProfile(UserProfileDTO userProfileDTO) {
        Long userId = StpUtil.getLoginIdAsLong();
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .set(User::getNickname, userProfileDTO.getNickname().strip())
                .set(User::getIntro, userProfileDTO.getIntro())
                .update();
        if (!updated) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
    }

    /**
     * 核对原账号身份和目标邮箱验证码，同时保存邮箱和验证时间
     *
     * @param emailVerificationDTO 目标邮箱及验证码
     * @throws BusinessException 身份未确认、账号失效或验证码无效
     */
    @Override
    public void updateCurrentUserEmail(EmailVerificationDTO emailVerificationDTO) {
        Long userId = getConfirmedUserId();
        verificationService.verifyEmailCode(emailVerificationDTO, EmailCodePurpose.BIND_EMAIL);
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .set(User::getEmail, emailVerificationDTO.getEmail())
                .set(User::getEmailVerifiedTime, LocalDateTime.now(clock))
                .update();
        if (!updated) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        StpUtil.closeSafe();
    }

    /**
     * 确认本人身份后设置密码并注销两端全部会话
     *
     * @param newPassword 本站新密码
     * @throws BusinessException 身份未确认或账号已失效
     */
    @Override
    public void updateCurrentUserPassword(String newPassword) {
        Long userId = getConfirmedUserId();
        String passwordHash = passwordEncoder.encode(newPassword);
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode())
                .set(User::getPasswordHash, passwordHash)
                .update();
        if (!updated) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        logoutUser(userId);
    }

    /**
     * 检查当前博客令牌是否已通过本人重新登录确认
     *
     * @return 当前用户 ID
     * @throws BusinessException 需要重新登录确认身份
     */
    @Override
    public Long getConfirmedUserId() {
        boolean confirmed = StpUtil.isSafe();
        if (!confirmed) {
            throw new BusinessException(401, "请重新登录确认身份");
        }
        return StpUtil.getLoginIdAsLong();
    }

    /**
     * 首次登录时一并创建账号、角色关联和平台绑定，确认身份时只接受原账号
     *
     * @param userOauth     平台身份及已有绑定
     * @param username      平台用户名
     * @param currentUserId 原博客用户 ID，普通登录为空
     * @return 博客令牌
     */
    @Override
    @Transactional
    public LoginTokenVO loginWithOauth(UserOauth userOauth, String username, Long currentUserId) {
        boolean confirmIdentity = currentUserId != null;
        if (confirmIdentity) {
            boolean sameAccount = currentUserId.equals(userOauth.getUserId());
            if (!sameAccount) {
                throw new BusinessException(401, "请使用当前账号重新登录");
            }
        }

        User user;
        if (userOauth.getId() == null) {
            boolean validUsername = ReUtil.isMatch(User.USERNAME_PATTERN, username);
            if (!validUsername) {
                username = "user_" + IdUtil.randomUUID();
            }
            user = new User()
                    .setUsername(username)
                    .setNickname(username)
                    .setStatus(StatusEnum.ENABLED.getCode());
            Long userId = registerRegularUser(user, true);
            userOauth.setUserId(userId);
            userOauthMapper.insert(userOauth);
        } else {
            user = getOauthUser(userOauth.getUserId());
            if (user.getStatus() != StatusEnum.ENABLED.getCode()) {
                throw new BusinessException(403, MessageConstants.ACCOUNT_DISABLED);
            }
            UserOauth binding = userOauthMapper.selectById(userOauth.getId());
            if (binding == null) {
                throw new BusinessException(400, "平台绑定已失效");
            }
        }
        // 授权期间原会话可能已被注销
        if (confirmIdentity) {
            Long sessionUserId = StpUtil.getLoginIdAsLong();
            if (!currentUserId.equals(sessionUserId)) {
                throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
            }
        }
        StpLogic blog = StpUtil.getStpLogic();
        LoginLog loginLog = loginLogService.createLoginLog(LoginEntryEnum.BLOG,
                userOauth.getSource().getLoginMethod());
        loginLog.setUserId(user.getId());
        return completeLogin(user, loginLog, blog, confirmIdentity, null);
    }

    /**
     * 确认本人身份后绑定平台，两个方向的重复绑定均由唯一索引阻止
     *
     * @param userOauth 待绑定的平台身份
     */
    @Override
    @Transactional
    public void bindUserOauth(UserOauth userOauth) {
        User user = getConfirmedUser();
        userOauth.setUserId(user.getId());
        userOauthMapper.insert(userOauth);
        StpUtil.closeSafe();
    }

    /**
     * 清除密码后只允许通过仍启用的已绑定平台登录
     */
    @Override
    @Transactional
    public void clearCurrentUserPassword() {
        User user = getConfirmedUser();
        requireRemainingPlatform(user.getId(), null);
        lambdaUpdate()
                .eq(User::getId, user.getId())
                .set(User::getPasswordHash, null)
                .update();
        logoutUser(user.getId());
    }

    /**
     * 解绑指定平台，未设置密码时须有另一个可用平台
     *
     * @param source 平台标识
     */
    @Override
    @Transactional
    public void unbindUserOauth(OauthSource source) {
        User user = getConfirmedUser();
        if (user.getPasswordHash() == null) {
            requireRemainingPlatform(user.getId(), source);
        }
        userOauthMapper.delete(Wrappers.<UserOauth>lambdaQuery()
                .eq(UserOauth::getUserId, user.getId())
                .eq(UserOauth::getSource, source));
        StpUtil.closeSafe();
    }

    /**
     * 查询第三方登录和绑定管理所需的账号信息
     *
     * @param userId 用户 ID
     * @return 账号 ID、密码哈希和状态
     * @throws BusinessException 账号不存在
     */
    private User getOauthUser(Long userId) {
        User user = lambdaQuery()
                .select(User::getId, User::getPasswordHash, User::getStatus)
                .eq(User::getId, userId)
                .one();
        if (user == null) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        return user;
    }

    /**
     * 核对本人身份并查询启用账号
     *
     * @return 本人账号
     */
    private User getConfirmedUser() {
        Long userId = getConfirmedUserId();
        User user = getOauthUser(userId);
        if (user.getStatus() != StatusEnum.ENABLED.getCode()) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        return user;
    }

    /**
     * 检查除待解绑平台外是否还有启用的第三方登录方式
     *
     * @param userId 用户 ID
     * @param source 待解绑的平台，清除密码时为空
     */
    private void requireRemainingPlatform(Long userId, OauthSource source) {
        List<OauthSource> enabledSources = userOauthProperties.getEnabledSources(websiteProperties.getBlog());
        if (!enabledSources.isEmpty()) {
            boolean available = userOauthMapper.exists(Wrappers.<UserOauth>lambdaQuery()
                    .eq(UserOauth::getUserId, userId)
                    .in(UserOauth::getSource, enabledSources)
                    .ne(source != null, UserOauth::getSource, source));
            if (available) {
                return;
            }
        }
        throw new BusinessException(409, "至少保留一种可用登录方式");
    }

    /**
     * 按用户 ID 倒序分页，批量生成本页的头像预览地址
     *
     * @param userQueryDTO 分页和筛选条件
     * @return 用户分页结果
     */
    @Override
    public PageResult<UserVO> getUserPage(UserQueryDTO userQueryDTO) {
        Page<UserVO> page = new Page<>(userQueryDTO.getPageNum(), userQueryDTO.getPageSize());
        Page<UserVO> users = userMapper.selectUserPage(page, userQueryDTO);
        List<String> avatars = CollUtil.map(users.getRecords(), UserVO::getAvatar, true);
        avatars = CollUtil.distinct(avatars);
        Map<String, String> avatarUrls = fileRecordService.getImageUrls(avatars);
        for (UserVO user : users.getRecords()) {
            if (user.getAvatar() != null) {
                user.setAvatarUrl(avatarUrls.get(user.getAvatar()));
            }
        }
        return PageResult.from(users);
    }

    /**
     * 查询账号资料和角色关联，包含停用角色
     *
     * @param userId 用户 ID
     * @return 用户详情及头像预览地址
     * @throws BusinessException 用户不存在
     */
    @Override
    public UserDetailVO getUserDetail(Long userId) {
        User user = getById(userId);
        if (user == null) {
            throw new BusinessException(404, MessageConstants.USER_NOT_FOUND);
        }
        UserDetailVO detail = BeanUtil.copyProperties(user, UserDetailVO.class);
        String avatarUrl = fileRecordService.getImageUrl(user.getAvatar());
        detail.setAvatarUrl(avatarUrl);
        List<Long> roleIds = userRoleService.getRoleIdsByUserId(userId);
        detail.setRoleIds(roleIds);
        return detail;
    }

    /**
     * 保存用户资料和初始密码哈希，邮箱初始未验证
     *
     * @param userCreateDTO 用户资料和初始密码
     * @return 新用户 ID
     * @throws BusinessException 指定头像未登记
     */
    @Override
    public Long addUser(UserCreateDTO userCreateDTO) {
        checkUserAvatar(userCreateDTO.getAvatar());
        User user = BeanUtil.copyProperties(userCreateDTO, User.class);
        user.setNickname(user.getNickname().strip());
        user.setPasswordHash(passwordEncoder.encode(userCreateDTO.getPassword()));
        user.setStatus(StatusEnum.ENABLED.getCode());
        save(user);
        return user.getId();
    }

    /**
     * 仅更新资料字段，换绑或清空邮箱时清除原验证时间
     *
     * @param userId  用户 ID
     * @param userDTO 用户资料
     * @throws BusinessException 用户或新头像不存在
     */
    @Override
    public void updateUser(Long userId, UserDTO userDTO) {
        User user = lambdaQuery()
                .select(User::getId, User::getAvatar, User::getEmail)
                .eq(User::getId, userId)
                .one();
        if (user == null) {
            throw new BusinessException(404, MessageConstants.USER_NOT_FOUND);
        }
        // 已删除的头像允许原样保留
        boolean avatarChanged = !Objects.equals(user.getAvatar(), userDTO.getAvatar());
        if (avatarChanged) {
            checkUserAvatar(userDTO.getAvatar());
        }
        boolean emailChanged = !Objects.equals(user.getEmail(), userDTO.getEmail());
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getUsername, userDTO.getUsername())
                .set(User::getNickname, userDTO.getNickname().strip())
                .set(emailChanged, User::getEmail, userDTO.getEmail())
                .set(emailChanged, User::getEmailVerifiedTime, null)
                .set(avatarChanged, User::getAvatar, userDTO.getAvatar())
                .set(User::getIntro, userDTO.getIntro())
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.USER_NOT_FOUND);
        }
    }

    /**
     * 校验新选的对象键是否来自头像上传
     *
     * @param avatar 头像对象键，空值表示不使用头像
     * @throws BusinessException 未找到对应的头像记录
     */
    private void checkUserAvatar(String avatar) {
        if (avatar == null) {
            return;
        }
        boolean avatarExists = fileRecordService.hasImages(Map.of(UploadEnum.USER_AVATAR, avatar));
        if (!avatarExists) {
            throw new BusinessException(404, "头像不存在");
        }
    }

    /**
     * 更新账号状态，停用后注销两端会话
     *
     * @param userId 用户 ID
     * @param status 1 启用，0 禁用
     * @throws BusinessException 用户不存在
     */
    @Override
    public void updateUserStatus(Long userId, Integer status) {
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getStatus, status)
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.USER_NOT_FOUND);
        }
        if (status == StatusEnum.DISABLED.getCode()) {
            logoutUser(userId);
        }
    }

    /**
     * 整批检查已有用户的内容，清理账号关联并保留历史记录
     *
     * @param userIds 待删除的用户 ID 列表
     * @throws BusinessException 待删除的用户仍有文章、评论或留言
     */
    @Override
    @Transactional
    public void deleteUsers(List<Long> userIds) {
        List<Long> existingIds = lambdaQuery()
                .select(User::getId)
                .in(User::getId, userIds)
                .list()
                .stream()
                .map(User::getId)
                .toList();
        if (existingIds.isEmpty()) {
            return;
        }
        boolean hasContent = userMapper.existsUserContent(existingIds);
        if (hasContent) {
            throw new BusinessException(409, "用户仍有文章、评论或留言，请先处理相关内容或停用账号");
        }

        userOauthMapper.delete(Wrappers.<UserOauth>lambdaQuery()
                .in(UserOauth::getUserId, existingIds));
        userRoleService.lambdaUpdate()
                .in(UserRole::getUserId, existingIds)
                .remove();
        articleLikeService.lambdaUpdate()
                .in(ArticleLike::getUserId, existingIds)
                .remove();
        subscriptionService.removeByIds(existingIds);
        friendLinkService.lambdaUpdate()
                .in(FriendLink::getUserId, existingIds)
                .set(FriendLink::getUserId, null)
                .update();
        pageViewService.lambdaUpdate()
                .in(PageView::getUserId, existingIds)
                .set(PageView::getUserId, null)
                .update();
        removeByIds(existingIds);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 删除提交后注销会话，回滚时保留原登录状态
             */
            @Override
            public void afterCommit() {
                existingIds.forEach(UserServiceImpl.this::logoutUser);
            }
        });
    }

    /**
     * 注销用户的全部博客和后台会话
     *
     * @param userId 用户 ID
     */
    private void logoutUser(Long userId) {
        StpUtil.logout(userId);
        SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).logout(userId);
    }
}
