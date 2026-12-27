package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.vo.site.PublicExperienceVO;

/**
 * 简历经历服务接口。
 */
public interface IExperienceService extends IService<CvExperience> {

    /**
     * 分页查询简历站可展示的经历。
     *
     * @param queryDTO 经历类型和分页参数
     * @return 仅含公开字段的经历分页结果
     */
    Page<PublicExperienceVO> publicList(PublicExperienceQueryDTO queryDTO);
}
