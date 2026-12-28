package com.xuan.mapper.site;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.site.CvExperience;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 简历经历 Mapper。
 */
@Mapper
public interface ExperienceMapper extends BaseMapper<CvExperience> {

    /**
     * 按提交顺序一次更新全部简历经历。
     *
     * @param ids 校验后的完整 ID 列表
     */
    void updateOrder(@Param("ids") List<Long> ids);
}
