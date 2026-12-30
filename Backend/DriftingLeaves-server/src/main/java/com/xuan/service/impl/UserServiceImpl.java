package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.User;
import com.xuan.mapper.UserMapper;
import com.xuan.service.UserService;
import org.springframework.stereotype.Service;

/**
 * 用户服务实现
 */
@Service("userService")
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
}
