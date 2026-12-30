package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Experience;
import xyz.xuan.server.mapper.ExperienceMapper;
import xyz.xuan.server.service.ExperienceService;
import org.springframework.stereotype.Service;

/**
 * 简历经历服务实现
 */
@Service("experienceService")
public class ExperienceServiceImpl extends ServiceImpl<ExperienceMapper, Experience> implements ExperienceService {
}
