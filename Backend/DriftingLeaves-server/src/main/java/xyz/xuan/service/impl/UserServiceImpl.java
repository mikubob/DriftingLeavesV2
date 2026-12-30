package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.User;
import xyz.xuan.mapper.UserMapper;
import xyz.xuan.service.UserService;
import org.springframework.stereotype.Service;

/**
 * 用户服务实现
 */
@Service("userService")
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
}
