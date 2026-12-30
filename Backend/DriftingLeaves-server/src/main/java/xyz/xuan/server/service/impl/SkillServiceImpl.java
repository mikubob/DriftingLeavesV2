package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Skill;
import xyz.xuan.server.mapper.SkillMapper;
import xyz.xuan.server.service.SkillService;
import org.springframework.stereotype.Service;

/**
 * 简历技能服务实现
 */
@Service("skillService")
public class SkillServiceImpl extends ServiceImpl<SkillMapper, Skill> implements SkillService {
}
