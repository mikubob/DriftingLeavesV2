package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.entity.CvSkill;
import com.xuan.vo.site.PublicSkillVO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 简历技能 Mapper。
 */
@Mapper
public interface SkillMapper extends BaseMapper<CvSkill> {

    /**
     * 按展示顺序分页查询已启用的技能。
     *
     * @param page 分页参数
     * @return 技能分页结果
     */
    Page<PublicSkillVO> pagePublicSkills(Page<PublicSkillVO> page);
}
