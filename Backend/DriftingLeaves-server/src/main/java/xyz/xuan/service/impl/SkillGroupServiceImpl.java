package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.SkillGroup;
import xyz.xuan.mapper.SkillGroupMapper;
import xyz.xuan.service.SkillGroupService;
import org.springframework.stereotype.Service;

/**
 * 简历技能分组服务实现
 */
@Service("skillGroupService")
public class SkillGroupServiceImpl extends ServiceImpl<SkillGroupMapper, SkillGroup> implements SkillGroupService {
}
