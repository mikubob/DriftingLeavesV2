package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.CvSkill;
import org.apache.ibatis.annotations.Mapper;

/**
 * 简历技能 Mapper。
 */
@Mapper
public interface SkillMapper extends BaseMapper<CvSkill> {
}
