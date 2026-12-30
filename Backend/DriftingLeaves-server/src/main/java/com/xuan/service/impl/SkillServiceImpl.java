package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Skill;
import com.xuan.mapper.SkillMapper;
import com.xuan.service.SkillService;
import org.springframework.stereotype.Service;

/**
 * 简历技能服务实现
 */
@Service("skillService")
public class SkillServiceImpl extends ServiceImpl<SkillMapper, Skill> implements SkillService {
}
