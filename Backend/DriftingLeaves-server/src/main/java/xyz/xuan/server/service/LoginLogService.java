package xyz.xuan.server.service;

import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.entity.LoginLog;

/**
 * 登录日志服务
 */
public interface LoginLogService extends IService<LoginLog> {

    /**
     * 采集登录入口和客户端信息
     *
     * @param stpLogic    当前端会话管理对象
     * @param loginMethod 登录方式
     * @return 待记录认证结果的登录日志
     */
    LoginLog createLoginLog(StpLogic stpLogic, String loginMethod);
}
