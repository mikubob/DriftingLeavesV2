package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 登录日志服务实现
 */
@Service("loginLogService")
@RequiredArgsConstructor
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements LoginLogService {

    private final HttpServletRequest request;
    private final Clock clock;

    /**
     * 根据登录入口和客户端信息创建登录日志
     *
     * @param stpLogic    当前端的会话管理对象
     * @param loginMethod 登录方式，分为用户名、邮箱和第三方平台
     * @return 待记录认证结果的登录日志
     */
    @Override
    public LoginLog createLoginLog(StpLogic stpLogic, String loginMethod) {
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
}
