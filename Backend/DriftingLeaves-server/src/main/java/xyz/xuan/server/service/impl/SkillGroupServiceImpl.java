package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Skill;
import xyz.xuan.pojo.entity.SkillGroup;
import xyz.xuan.pojo.vo.admin.CvGroupVO;
import xyz.xuan.server.mapper.SkillGroupMapper;
import xyz.xuan.server.mapper.SkillMapper;
import xyz.xuan.server.service.SkillGroupService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 维护技能分组名称、显示顺序和技能关联
 */
@Service("skillGroupService")
@RequiredArgsConstructor
public class SkillGroupServiceImpl extends ServiceImpl<SkillGroupMapper, SkillGroup> implements SkillGroupService {

    private final SkillMapper skillMapper;

    /**
     * 按显示顺序和 ID 升序查询全部分组
     *
     * @return 技能分组列表
     */
    @Override
    public List<CvGroupVO> getSkillGroups() {
        List<SkillGroup> skillGroups = lambdaQuery()
                .orderByAsc(SkillGroup::getOrderNum, SkillGroup::getId)
                .list();
        return BeanUtil.copyToList(skillGroups, CvGroupVO.class);
    }

    /**
     * 新增分组，使用数据库默认顺序
     *
     * @param name 分组名称
     * @return 新增分组的 ID
     * @throws BusinessException 名称重复或保存失败
     */
    @Override
    public Long addSkillGroup(String name) {
        SkillGroup skillGroup = SkillGroup.builder().name(name.strip()).build();
        try {
            boolean saved = save(skillGroup);
            if (!saved) {
                throw new BusinessException(500, "技能分组保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.SKILL_GROUP_NAME_CONFLICT);
        }
        return skillGroup.getId();
    }

    /**
     * 只修改分组名称，保留顺序和技能关联
     *
     * @param skillGroupId 分组 ID
     * @param name         分组名称
     * @throws BusinessException 分组不存在或名称重复
     */
    @Override
    public void updateSkillGroup(Long skillGroupId, String name) {
        SkillGroup skillGroup = SkillGroup.builder()
                .id(skillGroupId)
                .name(name.strip())
                .build();
        try {
            boolean updated = updateById(skillGroup);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.SKILL_GROUP_NOT_FOUND);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.SKILL_GROUP_NAME_CONFLICT);
        }
    }

    /**
     * 仅调整提交的排序项，任一分组不存在时整批回滚
     *
     * @param items 分组排序项
     * @throws BusinessException 分组不存在
     */
    @Override
    @Transactional
    public void updateSkillGroupOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            SkillGroup skillGroup = BeanUtil.copyProperties(item, SkillGroup.class);
            boolean updated = updateById(skillGroup);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.SKILL_GROUP_NOT_FOUND);
            }
        }
    }

    /**
     * 选中分组仍有关联技能时拒绝整批删除，隐藏技能也计入关联
     *
     * @param skillGroupIds 分组 ID 列表
     * @throws BusinessException 仍有关联技能
     */
    @Override
    @Transactional
    public void deleteSkillGroups(List<Long> skillGroupIds) {
        Set<Long> uniqueIds = new LinkedHashSet<>(skillGroupIds);
        boolean hasSkills = skillMapper.exists(Wrappers.<Skill>lambdaQuery()
                .in(Skill::getGroupId, uniqueIds));
        if (hasSkills) {
            throw new BusinessException(409, "请先移走分组内的全部技能");
        }
        removeByIds(uniqueIds);
    }
}
