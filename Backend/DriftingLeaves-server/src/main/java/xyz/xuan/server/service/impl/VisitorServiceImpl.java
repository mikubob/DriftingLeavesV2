package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Visitor;
import xyz.xuan.server.mapper.VisitorMapper;
import xyz.xuan.server.service.VisitorService;
import org.springframework.stereotype.Service;

/**
 * 访客服务实现
 */
@Service("visitorService")
public class VisitorServiceImpl extends ServiceImpl<VisitorMapper, Visitor> implements VisitorService {
}
