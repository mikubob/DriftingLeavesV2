package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.service.LoginLogService;
import org.springframework.stereotype.Service;

/**
 * 登录日志服务实现
 */
@Service("loginLogService")
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements LoginLogService {
}
