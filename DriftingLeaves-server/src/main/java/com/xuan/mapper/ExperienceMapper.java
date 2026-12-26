package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.entity.CvExperience;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 简历经历 Mapper。
 */
@Mapper
public interface ExperienceMapper extends BaseMapper<CvExperience> {

    /**
     * 按展示顺序分页查询已启用的经历。
     *
     * @param page 分页参数
     * @param experienceType 经历类型，为空时不限类型
     * @return 当前页经历，含待渲染的 Markdown 正文
     */
    Page<CvExperience> pagePublicExperiences(Page<CvExperience> page,
                                             @Param("experienceType") Integer experienceType);
}
