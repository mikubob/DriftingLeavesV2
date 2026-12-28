package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.CvSkill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 简历技能 Mapper。
 */
@Mapper
public interface SkillMapper extends BaseMapper<CvSkill> {

    /**
     * 按提交顺序一次更新全部简历技能。
     *
     * @param skillIds 校验后的完整 ID 列表
     */
    void updateSkillOrder(@Param("skillIds") List<Long> skillIds);
}
