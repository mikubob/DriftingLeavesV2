package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Experience;
import com.xuan.mapper.ExperienceMapper;
import com.xuan.service.ExperienceService;
import org.springframework.stereotype.Service;

/**
 * 简历经历服务实现
 */
@Service("experienceService")
public class ExperienceServiceImpl extends ServiceImpl<ExperienceMapper, Experience> implements ExperienceService {
}
