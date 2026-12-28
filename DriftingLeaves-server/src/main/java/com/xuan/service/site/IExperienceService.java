package com.xuan.service.site;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.site.ExperienceDTO;
import com.xuan.dto.site.ExperienceQueryDTO;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.ExperienceVO;
import com.xuan.vo.site.PublicExperienceVO;

import java.util.List;

/**
 * 简历经历服务接口。
 */
public interface IExperienceService {

    /**
     * 分页查询简历站可展示的经历。
     *
     * @param publicExperienceQueryDTO 分页和类型参数
     * @return 仅含公开字段的分页结果
     */
    IPage<PublicExperienceVO> pagePublicExperiences(PublicExperienceQueryDTO publicExperienceQueryDTO);

    /**
     * 查询后台简历经历。
     *
     * @param experienceQueryDTO 简历经历筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    IPage<ExperienceVO> pageExperiences(ExperienceQueryDTO experienceQueryDTO);

    /**
     * 新增简历经历。
     *
     * @param experienceDTO 简历经历表单
     * @return 含新 ID 的简历经历
     */
    ExperienceVO addExperience(ExperienceDTO experienceDTO);

    /**
     * 编辑简历经历。
     *
     * @param experienceId 简历经历 ID
     * @param experienceDTO 简历经历表单
     * @return 编辑后的简历经历
     */
    ExperienceVO updateExperience(Long experienceId, ExperienceDTO experienceDTO);

    /**
     * 批量显示或隐藏简历经历，跳过状态相同的记录。任一目标缺失时整批回滚。
     *
     * @param experienceIds 非空且互不重复的简历经历 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    void batchUpdateExperienceStatus(List<Long> experienceIds, Integer status);

    /**
     * 查询简历经历完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    List<OrderItemVO> getExperienceOrder();

    /**
     * 提交全部简历经历的 ID，每项恰好一次。即使顺序不变也从 0 重新编号。
     *
     * @param experienceIds 按目标顺序排列的所有简历经历 ID
     */
    void updateExperienceOrder(List<Long> experienceIds);

    /**
     * 批量删除简历经历，任一目标缺失时整批回滚。
     *
     * @param experienceIds 所选简历经历 ID 列表
     */
    void batchDeleteExperiences(List<Long> experienceIds);
}
