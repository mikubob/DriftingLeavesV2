package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.CvSkill;
import org.apache.ibatis.annotations.Mapper;

/**
 * 简历技能 Mapper。
 */
@Mapper
public interface SkillMapper extends BaseMapper<CvSkill> {
}
