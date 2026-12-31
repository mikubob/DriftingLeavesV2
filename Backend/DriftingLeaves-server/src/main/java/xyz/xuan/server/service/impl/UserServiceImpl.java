package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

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
}
