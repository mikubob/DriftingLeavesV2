package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.site.ExperienceDTO;
import com.xuan.dto.site.ExperienceQueryDTO;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.ExperienceVO;
import com.xuan.vo.site.PublicExperienceVO;

import java.util.List;

/**
 * 简历经历服务接口。
 */
public interface IExperienceService extends IService<CvExperience> {

    /**
     * 分页查询简历站可展示的经历。
     *
     * @param queryDTO 分页和类型参数
     * @return 仅含公开字段的分页结果
     */
    Page<PublicExperienceVO> publicList(PublicExperienceQueryDTO queryDTO);

    /**
     * 查询后台简历经历。
     *
     * @param queryDTO 简历经历筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    Page<ExperienceVO> list(ExperienceQueryDTO queryDTO);

    /**
     * 新增简历经历。
     *
     * @param form 简历经历表单
     * @return 含新 ID 的简历经历
     */
    ExperienceVO create(ExperienceDTO form);

    /**
     * 编辑简历经历。
     *
     * @param experienceId 简历经历 ID
     * @param form 简历经历表单
     * @return 编辑后的简历经历
     */
    ExperienceVO update(Long experienceId, ExperienceDTO form);

    /**
     * 批量修改简历经历状态。
     *
     * @param ids 所选记录 ID 列表
     * @param status 目标状态
     */
    void changeStatus(List<Long> ids, Integer status);

    /**
     * 查询简历经历完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    List<OrderItemVO> order();

    /**
     * 保存简历经历完整顺序。
     *
     * @param ids 全部记录的目标顺序
     */
    void reorder(List<Long> ids);

    /**
     * 批量删除简历经历。
     *
     * @param ids 所选简历经历 ID 列表
     */
    void delete(List<Long> ids);
}
