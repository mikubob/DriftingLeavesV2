package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.admin.SkillDTO;
import xyz.xuan.pojo.dto.admin.SkillQueryDTO;
import xyz.xuan.pojo.entity.Skill;
import xyz.xuan.pojo.vo.admin.SkillVO;
import xyz.xuan.pojo.vo.cv.PublicSkillGroupVO;

import java.util.List;

/**
 * 技能管理和公开展示
 */
public interface SkillService extends IService<Skill> {

    /**
     * 分页查询后台技能
     *
     * @param skillQueryDTO 分页和筛选条件
     * @return 包含图片预览地址的分页结果
     */
    PageResult<SkillVO> getSkillPage(SkillQueryDTO skillQueryDTO);

    /**
     * 查询后台技能详情
     *
     * @param skillId 技能 ID
     * @return 技能资料和预览地址
     */
    SkillVO getSkillDetail(Long skillId);

    /**
     * 按分组查询简历公开技能
     *
     * @return 按展示顺序排列的可见技能
     */
    List<PublicSkillGroupVO> getPublicSkills();

    /**
     * 新增默认显示的技能
     *
     * @param skillDTO 技能表单
     * @return 新增技能的 ID
     */
    Long addSkill(SkillDTO skillDTO);

    /**
     * 编辑技能资料和所属分组
     *
     * @param skillId  技能 ID
     * @param skillDTO 技能表单
     */
    void updateSkill(Long skillId, SkillDTO skillDTO);

    /**
     * 调整指定技能的展示顺序
     *
     * @param items 技能排序项
     */
    void updateSkillOrder(List<OrderItemDTO> items);

    /**
     * 统一设置指定技能的显示状态
     *
     * @param skillIds  技能 ID 列表
     * @param isVisible 0 隐藏，1 显示
     */
    void updateSkillVisibility(List<Long> skillIds, Integer isVisible);

    /**
     * 批量删除技能
     *
     * @param skillIds 技能 ID 列表
     */
    void deleteSkills(List<Long> skillIds);
}
