package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;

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
     * @param loginEntry  登录入口
     * @param loginMethod 登录方式，分为用户名、邮箱和第三方平台
     * @return 待记录认证结果的登录日志
     */
    @Override
    public LoginLog createLoginLog(LoginEntryEnum loginEntry, LoginMethodEnum loginMethod) {
        String clientIp = IpUtils.getClientIp(request);
        BrowserUtils.ClientInfo clientInfo = BrowserUtils.parseClientInfo(request);
        return LoginLog.builder()
                .loginEntry(loginEntry.name())
                .loginMethod(loginMethod.name())
                .ipAddress(clientIp)
                .region(AddressUtils.getRegion(IpUtils.toBytes(clientIp)).displayName())
                .browser(clientInfo.getBrowser())
                .deviceType(clientInfo.getDeviceType())
                .loginTime(LocalDateTime.now(clock))
                .build();
    }
}
