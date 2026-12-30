package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Visitor;
import com.xuan.mapper.VisitorMapper;
import com.xuan.service.VisitorService;
import org.springframework.stereotype.Service;

/**
 * 访客服务实现
 */
@Service("visitorService")
public class VisitorServiceImpl extends ServiceImpl<VisitorMapper, Visitor> implements VisitorService {
}
