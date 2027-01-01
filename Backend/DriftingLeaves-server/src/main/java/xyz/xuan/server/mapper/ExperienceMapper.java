package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import xyz.xuan.pojo.entity.Experience;
import xyz.xuan.pojo.vo.cv.PublicExperienceTypeVO;

import java.util.List;

/**
 * 简历经历映射
 */
public interface ExperienceMapper extends BaseMapper<Experience> {

    /**
     * 查询可见经历及所属类型，按两级顺序归组
     *
     * @return 非空类型和公开经历
     */
    List<PublicExperienceTypeVO> selectPublicExperiences();
}
