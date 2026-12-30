package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.bean.BeanUtil;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.ResponseHeaderOverrides;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.properties.OssProperties;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;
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
    private final ObjectProvider<OSS> ossClient;
    private final OssProperties ossProperties;

    /**
     * 校验账号和密码，登录后台时还需校验后台访问权限。
     * 认证失败时保留登录日志，仅在成功时更新用户的最近登录信息。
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
     * 根据登录入口和本次请求获取登录日志的基本信息
     *
     * @param stpLogic    当前端的会话管理对象
     * @param loginMethod 登录方式，分为用户名和邮箱
     * @return 尚未填写认证结果的登录日志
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
     * 查询当前用户的账号资料，生成头像访问地址并获取有效授权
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
        if (user.getAvatar() != null) {
            // 浏览器直接访问 OSS，头像响应也要禁止缓存。
            ResponseHeaderOverrides responseHeaders = new ResponseHeaderOverrides();
            responseHeaders.setCacheControl("no-store");
            GeneratePresignedUrlRequest avatarRequest = new GeneratePresignedUrlRequest(
                    ossProperties.getBucket(), user.getAvatar());
            avatarRequest.setExpiration(Date.from(clock.instant().plus(1, ChronoUnit.HOURS)));
            avatarRequest.setResponseHeaders(responseHeaders);
            String avatarUrl = ossClient.getObject().generatePresignedUrl(avatarRequest).toString();
            userProfile.setAvatar(avatarUrl);
        }
        var sources = userOauthService.lambdaQuery()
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
}
