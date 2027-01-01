package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import xyz.xuan.pojo.entity.Skill;
import xyz.xuan.pojo.vo.cv.PublicSkillGroupVO;

import java.util.List;

/**
 * 简历技能映射
 */
public interface SkillMapper extends BaseMapper<Skill> {

    /**
     * 查询可见技能及所属分组，按两级顺序归组
     *
     * @return 非空分组和公开技能
     */
    List<PublicSkillGroupVO> selectPublicSkills();
}
