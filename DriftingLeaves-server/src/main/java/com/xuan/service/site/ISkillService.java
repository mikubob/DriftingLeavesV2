package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.dto.site.SkillDTO;
import com.xuan.entity.site.CvSkill;
import com.xuan.vo.site.PublicSkillVO;
import com.xuan.vo.site.SkillVO;

import java.util.List;

/**
 * 简历技能服务接口。
 */
public interface ISkillService extends IService<CvSkill> {

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param queryDTO 分页参数
     * @return 仅含公开字段的分页结果
     */
    Page<PublicSkillVO> publicList(PageQueryDTO queryDTO);

    /**
     * 查询后台简历技能。
     *
     * @param queryDTO 简历技能筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    List<SkillVO> list(CatalogQueryDTO queryDTO);

    /**
     * 新增简历技能。
     *
     * @param form 简历技能表单
     * @return 含新 ID 的简历技能
     */
    SkillVO create(SkillDTO form);

    /**
     * 编辑简历技能。
     *
     * @param skillId 简历技能 ID
     * @param form 简历技能表单
     * @return 编辑后的简历技能
     */
    SkillVO update(Long skillId, SkillDTO form);

    /**
     * 批量修改简历技能状态。
     *
     * @param ids 所选记录 ID 列表
     * @param status 目标状态
     */
    void changeStatus(List<Long> ids, Integer status);

    /**
     * 保存简历技能完整顺序。
     *
     * @param ids 全部记录的目标顺序
     */
    void reorder(List<Long> ids);

    /**
     * 批量删除简历技能。
     *
     * @param ids 所选简历技能 ID 列表
     */
    void delete(List<Long> ids);
}
