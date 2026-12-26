package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.CvExperience;
import org.apache.ibatis.annotations.Mapper;

/**
 * 简历经历 Mapper。
 */
@Mapper
public interface ExperienceMapper extends BaseMapper<CvExperience> {
}
