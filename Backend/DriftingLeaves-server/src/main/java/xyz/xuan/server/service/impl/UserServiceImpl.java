package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.dto.admin.UserCreateDTO;
import xyz.xuan.pojo.dto.admin.UserDTO;
import xyz.xuan.pojo.dto.admin.UserQueryDTO;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.pojo.entity.FileRecord;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.pojo.vo.admin.UserDetailVO;
import xyz.xuan.pojo.vo.admin.UserVO;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.service.ArticleLikeService;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.FriendLinkService;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.SubscriptionService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 用户服务实现
 */
@Service("userService")
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final BCryptPasswordEncoder passwordEncoder;
    private final LoginLogMapper loginLogMapper;
    private final UserOauthService userOauthService;
    private final HttpServletRequest request;
    private final Clock clock;
    private final FileRecordService fileRecordService;
    private final UserRoleService userRoleService;
    private final ArticleLikeService articleLikeService;
    private final SubscriptionService subscriptionService;
    private final FriendLinkService friendLinkService;
    private final PageViewService pageViewService;

    /**
     * 使用本站密码登录，后台登录另需入口权限。
     * 认证失败仍保留日志，最近登录信息仅在成功时更新。
     *
     * @param passwordLoginDTO 登录账号和密码
     * @param stpLogic         当前端的会话管理对象
     * @return 登录令牌及剩余有效时间
     * @throws BusinessException 账号或密码错误、账号停用或无后台访问权限
     */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public LoginTokenVO loginWithPassword(PasswordLoginDTO passwordLoginDTO, StpLogic stpLogic) {
        String account = passwordLoginDTO.getAccount();
        String loginMethod = "USERNAME";
        LambdaQueryChainWrapper<User> userQuery = lambdaQuery()
                .select(User::getId, User::getPasswordHash, User::getStatus);
        if (account.contains("@")) {
            loginMethod = "EMAIL";
            userQuery.eq(User::getEmail, account)
                    .isNotNull(User::getEmailVerifiedTime);
        } else {
            userQuery.eq(User::getUsername, account);
        }
        User user = userQuery.one();

        LoginLog loginLog = createLoginLog(stpLogic, loginMethod);
        if (user == null) {
            throw recordLoginFailure(loginLog, 401, "账号或密码错误");
        }
        loginLog.setUserId(user.getId());
        String passwordHash = user.getPasswordHash();
        if (passwordHash == null) {
            throw recordLoginFailure(loginLog, 401, "账号或密码错误");
        }
        boolean passwordMatches = passwordEncoder.matches(passwordLoginDTO.getPassword(), passwordHash);
        if (!passwordMatches) {
            throw recordLoginFailure(loginLog, 401, "账号或密码错误");
        }
        if (user.getStatus() != 1) {
            throw recordLoginFailure(loginLog, 403, "账号已停用");
        }
        if ("admin".equals(stpLogic.getLoginType())) {
            boolean hasAdminAccess = stpLogic.hasPermission(user.getId(), "admin:access");
            if (!hasAdminAccess) {
                throw recordLoginFailure(loginLog, 403, "无后台访问权限");
            }
        }

        lambdaUpdate()
                .eq(User::getId, user.getId())
                .set(User::getLastLoginTime, loginLog.getLoginTime())
                .set(User::getLastLoginIp, loginLog.getIpAddress())
                .set(User::getLastLoginLocation, loginLog.getRegion())
                .update();
        loginLog.setSuccess(1);
        loginLogMapper.insert(loginLog);

        stpLogic.login(user.getId());
        return new LoginTokenVO(stpLogic.getTokenValue(), stpLogic.getTokenTimeout());
    }

    /**
     * 根据登录入口和客户端信息创建登录日志
     *
     * @param stpLogic    当前端的会话管理对象
     * @param loginMethod 登录方式，分为用户名和邮箱
     * @return 待记录认证结果的登录日志
     */
    private LoginLog createLoginLog(StpLogic stpLogic, String loginMethod) {
        String clientIp = IpUtils.getClientIp(request);
        BrowserUtils.ClientInfo clientInfo = BrowserUtils.parseClientInfo(request);
        return LoginLog.builder()
                .loginEntry(stpLogic.getLoginType().toUpperCase(Locale.ROOT))
                .loginMethod(loginMethod)
                .ipAddress(clientIp)
                .region(AddressUtils.getRegion(IpUtils.toBytes(clientIp)).displayName())
                .browser(clientInfo.getBrowser())
                .deviceType(clientInfo.getDeviceType())
                .loginTime(LocalDateTime.now(clock))
                .build();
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
        loginLog.setSuccess(0);
        loginLog.setFailureReason(failureReason);
        loginLogMapper.insert(loginLog);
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
        if (user == null || user.getStatus() != 1) {
            throw new BusinessException(401, "登录已失效");
        }

        UserProfileVO userProfile = BeanUtil.copyProperties(user, UserProfileVO.class, "avatar");
        if (user.getPasswordHash() != null) {
            userProfile.setHasPassword(1);
        }
        userProfile.setAvatar(fileRecordService.getImageUrl(user.getAvatar()));
        List<String> sources = userOauthService.lambdaQuery()
                .select(UserOauth::getSource)
                .eq(UserOauth::getUserId, userId)
                .list()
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
                .eq(User::getStatus, 1)
                .exists();
        if (!accountEnabled) {
            throw new BusinessException(401, "登录已失效");
        }

        ImageUploadVO image = fileRecordService.uploadUserAvatar(file, userId, userId);
        // 上传期间账号可能被停用或删除
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .eq(User::getStatus, 1)
                .set(User::getAvatar, image.getKey())
                .update();
        if (!updated) {
            throw new BusinessException(401, "登录已失效");
        }
        return new UserAvatarVO(image.getUrl());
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
        Page<UserVO> users = baseMapper.selectUserPage(page, userQueryDTO);
        List<String> avatars = users.getRecords()
                .stream()
                .map(UserVO::getAvatar)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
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
            throw new BusinessException(404, "用户不存在");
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
        user.setStatus(1);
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
            throw new BusinessException(404, "用户不存在");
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
            throw new BusinessException(404, "用户不存在");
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
        boolean avatarExists = fileRecordService.lambdaQuery()
                .eq(FileRecord::getObjectKey, avatar)
                .eq(FileRecord::getPurpose, "USER_AVATAR")
                .exists();
        if (!avatarExists) {
            throw new BusinessException(404, "头像不存在");
        }
    }

    /**
     * 更新账号状态，停用后注销两端会话
     *
     * @param userId 用户 ID
     * @param status 1 启用，0 禁用
     * @throws BusinessException 用户不存在或尝试停用本人
     */
    @Override
    public void updateUserStatus(Long userId, Integer status) {
        if (status == 0) {
            Long operatorId = SaManager.getStpLogic("admin").getLoginIdAsLong();
            if (userId.equals(operatorId)) {
                throw new BusinessException(409, "不能停用本人账号");
            }
        }
        boolean updated = lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getStatus, status)
                .update();
        if (!updated) {
            throw new BusinessException(404, "用户不存在");
        }
        if (status == 0) {
            logoutUser(userId);
        }
    }

    /**
     * 锁定实际存在的用户，整批检查内容后清理账号关联并保留历史记录
     *
     * @param userIds 待删除的用户 ID 列表
     * @throws BusinessException 包含本人或仍有文章、评论、留言的用户
     */
    @Override
    @Transactional
    public void deleteUsers(List<Long> userIds) {
        Long operatorId = SaManager.getStpLogic("admin").getLoginIdAsLong();
        if (userIds.contains(operatorId)) {
            throw new BusinessException(409, "不能删除本人账号");
        }
        List<Long> existingIds = lambdaQuery()
                .select(User::getId)
                .in(User::getId, userIds)
                .last("FOR UPDATE")
                .list()
                .stream()
                .map(User::getId)
                .toList();
        if (existingIds.isEmpty()) {
            return;
        }
        boolean hasContent = baseMapper.existsUserContent(existingIds);
        if (hasContent) {
            throw new BusinessException(409, "用户仍有文章、评论或留言，请先处理相关内容或停用账号");
        }

        userOauthService.lambdaUpdate()
                .in(UserOauth::getUserId, existingIds)
                .remove();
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
        SaManager.getStpLogic("admin").logout(userId);
    }
}
