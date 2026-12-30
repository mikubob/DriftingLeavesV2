package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.ExperienceType;
import xyz.xuan.server.mapper.ExperienceTypeMapper;
import xyz.xuan.server.service.ExperienceTypeService;
import org.springframework.stereotype.Service;

/**
 * 简历经历类型服务实现
 */
@Service("experienceTypeService")
public class ExperienceTypeServiceImpl extends ServiceImpl<ExperienceTypeMapper, ExperienceType> implements ExperienceTypeService {
}
