package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.entity.site.CvSkill;
import com.xuan.vo.site.PublicSkillVO;

/**
 * 简历技能服务接口。
 */
public interface ISkillService extends IService<CvSkill> {

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param queryDTO 分页参数
     * @return 技能分页结果
     */
    Page<PublicSkillVO> publicList(PageQueryDTO queryDTO);
}
