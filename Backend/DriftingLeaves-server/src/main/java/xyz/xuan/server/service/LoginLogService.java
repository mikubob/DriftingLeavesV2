package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;

/**
 * 登录日志服务
 */
public interface LoginLogService extends IService<LoginLog> {

    /**
     * 采集登录入口和客户端信息
     *
     * @param loginEntry  登录入口
     * @param loginMethod 登录方式
     * @return 待记录认证结果的登录日志
     */
    LoginLog createLoginLog(LoginEntryEnum loginEntry, LoginMethodEnum loginMethod);
}
