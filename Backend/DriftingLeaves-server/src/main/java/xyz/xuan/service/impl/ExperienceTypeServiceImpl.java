package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.ExperienceType;
import xyz.xuan.mapper.ExperienceTypeMapper;
import xyz.xuan.service.ExperienceTypeService;
import org.springframework.stereotype.Service;

/**
 * 简历经历类型服务实现
 */
@Service("experienceTypeService")
public class ExperienceTypeServiceImpl extends ServiceImpl<ExperienceTypeMapper, ExperienceType> implements ExperienceTypeService {
}
