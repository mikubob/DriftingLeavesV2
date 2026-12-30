package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.UserOauth;
import xyz.xuan.mapper.UserOauthMapper;
import xyz.xuan.service.UserOauthService;
import org.springframework.stereotype.Service;

/**
 * 第三方账号绑定服务实现
 */
@Service("userOauthService")
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService {
}
