package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.server.mapper.UserOauthMapper;
import xyz.xuan.server.service.UserOauthService;
import org.springframework.stereotype.Service;

/**
 * 第三方账号绑定服务实现
 */
@Service("userOauthService")
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService {
}
