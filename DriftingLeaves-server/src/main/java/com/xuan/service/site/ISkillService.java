package com.xuan.service.site;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.dto.site.SkillDTO;
import com.xuan.vo.site.PublicSkillVO;
import com.xuan.vo.site.SkillVO;

import java.util.List;

/**
 * 简历技能服务接口。
 */
public interface ISkillService {

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param skillPageQueryDTO 分页参数
     * @return 仅含公开字段的分页结果
     */
    IPage<PublicSkillVO> pagePublicSkills(PageQueryDTO skillPageQueryDTO);

    /**
     * 查询后台简历技能。
     *
     * @param skillQueryDTO 简历技能筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    List<SkillVO> listSkills(CatalogQueryDTO skillQueryDTO);

    /**
     * 新增简历技能。
     *
     * @param skillDTO 简历技能表单
     * @return 含新 ID 的简历技能
     */
    SkillVO addSkill(SkillDTO skillDTO);

    /**
     * 编辑简历技能。
     *
     * @param skillId 简历技能 ID
     * @param skillDTO 简历技能表单
     * @return 编辑后的简历技能
     */
    SkillVO updateSkill(Long skillId, SkillDTO skillDTO);

    /**
     * 批量显示或隐藏简历技能，跳过状态相同的记录。任一目标缺失时整批回滚。
     *
     * @param skillIds 非空且互不重复的简历技能 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    void batchUpdateSkillStatus(List<Long> skillIds, Integer status);

    /**
     * 提交全部简历技能的 ID，每项恰好一次。即使顺序不变也从 0 重新编号。
     *
     * @param skillIds 按目标顺序排列的所有简历技能 ID
     */
    void updateSkillOrder(List<Long> skillIds);

    /**
     * 批量删除简历技能，任一目标缺失时整批回滚。
     *
     * @param skillIds 所选简历技能 ID 列表
     */
    void batchDeleteSkills(List<Long> skillIds);
}
