package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.SkillGroup;
import xyz.xuan.pojo.vo.admin.CvGroupVO;

import java.util.List;

/**
 * 技能分组服务
 */
public interface SkillGroupService extends IService<SkillGroup> {

    /**
     * 查询全部技能分组
     *
     * @return 按显示顺序排列的分组列表
     */
    List<CvGroupVO> getSkillGroups();

    /**
     * 新增技能分组
     *
     * @param name 分组名称
     * @return 新增分组的 ID
     */
    Long addSkillGroup(String name);

    /**
     * 修改技能分组名称
     *
     * @param skillGroupId 分组 ID
     * @param name         分组名称
     */
    void updateSkillGroup(Long skillGroupId, String name);

    /**
     * 调整指定技能分组的显示顺序
     *
     * @param items 分组排序项
     */
    void updateSkillGroupOrder(List<OrderItemDTO> items);

    /**
     * 批量删除没有关联技能的分组
     *
     * @param skillGroupIds 分组 ID 列表
     */
    void deleteSkillGroups(List<Long> skillGroupIds);
}
