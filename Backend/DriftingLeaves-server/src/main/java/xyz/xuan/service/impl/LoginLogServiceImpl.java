package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.LoginLog;
import xyz.xuan.mapper.LoginLogMapper;
import xyz.xuan.service.LoginLogService;
import org.springframework.stereotype.Service;

/**
 * 登录日志服务实现
 */
@Service("loginLogService")
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements LoginLogService {
}
