package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.blog.UserOauthCallbackDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.OauthAction;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.pojo.enums.ResultEnum;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserOauthAuthorizeVO;
import xyz.xuan.pojo.vo.UserOauthCallbackVO;
import xyz.xuan.server.mapper.UserOauthMapper;
import xyz.xuan.server.oauth.JustAuthClient;
import xyz.xuan.server.oauth.JustAuthClient.Identity;
import xyz.xuan.server.oauth.JustAuthStateCache;
import xyz.xuan.server.oauth.JustAuthStateCache.Authorization;
import xyz.xuan.server.properties.UserOauthProperties;
import xyz.xuan.server.properties.UserOauthProperties.Provider;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserService;

import java.net.URI;
import java.util.List;

/**
 * 第三方授权状态、登录与绑定
 */
@Service("userOauthService")
@RequiredArgsConstructor
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService {

    private final UserOauthProperties userOauthProperties;
    private final WebsiteProperties websiteProperties;
    private final HttpServletRequest request;
    private final JustAuthClient justAuthClient;
    private final JustAuthStateCache stateCache;
    private final UserService userService;
    private final LoginLogService loginLogService;

    /**
     * 查询配置完整且回跳地址正确的平台
     *
     * @return 可用平台标识
     */
    @Override
    public List<OauthSource> getEnabledSources() {
        return userOauthProperties.getEnabledSources(websiteProperties.getBlog());
    }

    /**
     * 校验平台和浏览器来源，授权地址不接受客户端指定
     *
     * @param source 平台标识
     * @return 已启用的应用配置
     */
    private Provider getEnabledProvider(OauthSource source) {
        Provider provider = userOauthProperties.getProvider(source);
        boolean enabled = getEnabledSources().contains(source);
        if (!enabled) {
            throw new BusinessException(404, "平台未启用");
        }
        String origin = request.getHeader("Origin");
        if (origin != null) {
            URI blog = websiteProperties.getBlog();
            String blogOrigin = blog.getScheme() + "://" + blog.getRawAuthority();
            if (!blogOrigin.equals(origin)) {
                throw new BusinessException(403, "授权来源无效");
            }
        }
        return provider;
    }

    /**
     * 记录平台、用途和原会话，未登录时只能发起普通登录
     *
     * @param source 平台标识
     * @param action 授权用途
     * @return 带一次性状态值的授权地址
     */
    @Override
    public UserOauthAuthorizeVO authorize(OauthSource source, OauthAction action) {
        Provider provider = getEnabledProvider(source);
        Authorization authorization = stateCache.getAuthorization();
        authorization.setSource(source);
        authorization.setAction(action);
        authorization.setRedirectUri(provider.getRedirectUri());
        String token = StpUtil.getTokenValue();
        if (action == OauthAction.BIND) {
            Long userId = userService.getConfirmedUserId();
            authorization.setUserId(userId);
        } else if (StrUtil.isNotBlank(token)) {
            Long userId = StpUtil.getLoginIdAsLong();
            authorization.setUserId(userId);
        }
        if (authorization.getUserId() != null) {
            authorization.setSessionHash(DigestUtils.sha256Hex(token));
        }
        String url = justAuthClient.authorize(provider);
        return new UserOauthAuthorizeVO(url);
    }

    /**
     * 原子消费授权状态，按服务端保存的用途完成回调
     *
     * @param source               平台标识
     * @param userOauthCallbackDTO 授权码和状态值
     * @return 登录令牌或绑定结果
     */
    @Override
    public UserOauthCallbackVO completeAuthorization(OauthSource source, UserOauthCallbackDTO userOauthCallbackDTO) {
        Provider provider = getEnabledProvider(source);
        Authorization authorization = stateCache.consume(userOauthCallbackDTO.getState());
        if (source != authorization.getSource()) {
            throw new BusinessException(400, "授权平台不匹配");
        }
        String redirectUri = provider.getRedirectUri();
        if (!redirectUri.equals(authorization.getRedirectUri())) {
            throw new BusinessException(400, "授权回跳地址不匹配");
        }
        checkSession(authorization);
        Long loginUserId = null;
        try {
            stateCache.consumeCode(userOauthCallbackDTO.getCode());
            Identity identity = justAuthClient.login(provider, userOauthCallbackDTO);
            UserOauth userOauth = UserOauth.builder()
                    .source(source)
                    .uuid(identity.getUuid())
                    .build();
            if (authorization.getAction() == OauthAction.BIND) {
                userService.bindUserOauth(userOauth);
                return new UserOauthCallbackVO(OauthAction.BIND, null, null);
            }

            UserOauth binding = lambdaQuery()
                    .eq(UserOauth::getSource, source)
                    .eq(UserOauth::getUuid, identity.getUuid())
                    .one();
            if (binding != null) {
                userOauth = binding;
                loginUserId = binding.getUserId();
            }
            LoginTokenVO login = userService.loginWithOauth(userOauth, identity.getUsername(),
                    authorization.getUserId());
            return new UserOauthCallbackVO(OauthAction.LOGIN, login.getToken(), login.getExpiresIn());
        } catch (BusinessException exception) {
            recordLoginFailure(authorization, loginUserId, exception.getMessage());
            throw exception;
        } catch (DataIntegrityViolationException exception) {
            String reason = MessageConstants.DATA_CONFLICT;
            if (exception instanceof DuplicateKeyException) {
                reason = "平台身份已被使用或本账号已绑定该平台";
            }
            recordLoginFailure(authorization, loginUserId, reason);
            throw new BusinessException(409, reason);
        }
    }

    /**
     * 绑定和身份确认须沿用原博客会话，普通登录不能在回调时升级为身份确认
     *
     * @param authorization 发起时的授权信息
     */
    private void checkSession(Authorization authorization) {
        String token = StpUtil.getTokenValue();
        if (authorization.getUserId() == null) {
            if (StrUtil.isNotBlank(token)) {
                throw new BusinessException(401, MessageConstants.OAUTH_SESSION_MISMATCH);
            }
            return;
        }
        if (StrUtil.isBlank(token)) {
            throw new BusinessException(401, MessageConstants.OAUTH_SESSION_MISMATCH);
        }
        String sessionHash = DigestUtils.sha256Hex(token);
        if (!sessionHash.equals(authorization.getSessionHash())) {
            throw new BusinessException(401, MessageConstants.OAUTH_SESSION_MISMATCH);
        }
        Long userId;
        if (authorization.getAction() == OauthAction.BIND) {
            userId = userService.getConfirmedUserId();
        } else {
            userId = StpUtil.getLoginIdAsLong();
        }
        if (!userId.equals(authorization.getUserId())) {
            throw new BusinessException(401, MessageConstants.OAUTH_SESSION_MISMATCH);
        }
    }

    /**
     * 登录事务回滚后保留业务失败原因，绑定不计为登录
     *
     * @param authorization 授权信息
     * @param userId        匹配到的账号，无法识别时为空
     * @param reason        业务失败原因
     */
    private void recordLoginFailure(Authorization authorization, Long userId, String reason) {
        if (authorization.getAction() != OauthAction.LOGIN) {
            return;
        }
        LoginLog loginLog = loginLogService.createLoginLog(LoginEntryEnum.BLOG,
                authorization.getSource().getLoginMethod());
        loginLog.setUserId(userId);
        loginLog.setSuccess(ResultEnum.FAILURE.getCode());
        loginLog.setFailureReason(reason);
        loginLogService.save(loginLog);
    }
}
