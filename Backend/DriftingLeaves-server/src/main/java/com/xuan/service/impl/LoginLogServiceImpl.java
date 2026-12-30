package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.LoginLog;
import com.xuan.mapper.LoginLogMapper;
import com.xuan.service.LoginLogService;
import org.springframework.stereotype.Service;

/**
 * 登录日志服务实现
 */
@Service("loginLogService")
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements LoginLogService {
}
