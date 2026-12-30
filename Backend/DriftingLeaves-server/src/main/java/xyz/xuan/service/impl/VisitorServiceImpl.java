package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Visitor;
import xyz.xuan.mapper.VisitorMapper;
import xyz.xuan.service.VisitorService;
import org.springframework.stereotype.Service;

/**
 * 访客服务实现
 */
@Service("visitorService")
public class VisitorServiceImpl extends ServiceImpl<VisitorMapper, Visitor> implements VisitorService {
}
