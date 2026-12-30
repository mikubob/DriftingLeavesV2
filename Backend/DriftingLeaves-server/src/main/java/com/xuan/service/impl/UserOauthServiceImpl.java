package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.UserOauth;
import com.xuan.mapper.UserOauthMapper;
import com.xuan.service.UserOauthService;
import org.springframework.stereotype.Service;

/**
 * 第三方账号绑定服务实现
 */
@Service("userOauthService")
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService {
}
