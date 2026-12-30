package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.SkillGroup;
import xyz.xuan.server.mapper.SkillGroupMapper;
import xyz.xuan.server.service.SkillGroupService;
import org.springframework.stereotype.Service;

/**
 * 简历技能分组服务实现
 */
@Service("skillGroupService")
public class SkillGroupServiceImpl extends ServiceImpl<SkillGroupMapper, SkillGroup> implements SkillGroupService {
}
