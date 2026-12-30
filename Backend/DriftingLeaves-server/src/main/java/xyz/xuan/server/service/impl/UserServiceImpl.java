package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.service.UserService;
import org.springframework.stereotype.Service;

/**
 * 用户服务实现
 */
@Service("userService")
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
}
