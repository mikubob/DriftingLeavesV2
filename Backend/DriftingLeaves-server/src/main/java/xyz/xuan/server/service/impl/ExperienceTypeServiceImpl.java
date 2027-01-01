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
import xyz.xuan.pojo.entity.Experience;
import xyz.xuan.pojo.entity.ExperienceType;
import xyz.xuan.pojo.vo.admin.ExperienceTypeVO;
import xyz.xuan.server.mapper.ExperienceMapper;
import xyz.xuan.server.mapper.ExperienceTypeMapper;
import xyz.xuan.server.service.ExperienceTypeService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 维护经历类型名称、显示顺序和经历关联
 */
@Service("experienceTypeService")
@RequiredArgsConstructor
public class ExperienceTypeServiceImpl extends ServiceImpl<ExperienceTypeMapper, ExperienceType> implements ExperienceTypeService {

    private final ExperienceMapper experienceMapper;

    /**
     * 按显示顺序和 ID 升序查询全部类型
     *
     * @return 经历类型列表
     */
    @Override
    public List<ExperienceTypeVO> getExperienceTypes() {
        List<ExperienceType> experienceTypes = lambdaQuery()
                .orderByAsc(ExperienceType::getOrderNum, ExperienceType::getId)
                .list();
        return BeanUtil.copyToList(experienceTypes, ExperienceTypeVO.class);
    }

    /**
     * 新增类型，使用数据库默认顺序
     *
     * @param name 类型名称
     * @return 新增类型的 ID
     * @throws BusinessException 名称重复或保存失败
     */
    @Override
    public Long addExperienceType(String name) {
        ExperienceType experienceType = ExperienceType.builder().name(name.strip()).build();
        try {
            boolean saved = save(experienceType);
            if (!saved) {
                throw new BusinessException(500, "经历类型保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.EXPERIENCE_TYPE_NAME_CONFLICT);
        }
        return experienceType.getId();
    }

    /**
     * 只修改类型名称，保留顺序和经历关联
     *
     * @param experienceTypeId 类型 ID
     * @param name             类型名称
     * @throws BusinessException 类型不存在或名称重复
     */
    @Override
    public void updateExperienceType(Long experienceTypeId, String name) {
        ExperienceType experienceType = ExperienceType.builder()
                .id(experienceTypeId)
                .name(name.strip())
                .build();
        try {
            boolean updated = updateById(experienceType);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.EXPERIENCE_TYPE_NOT_FOUND);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.EXPERIENCE_TYPE_NAME_CONFLICT);
        }
    }

    /**
     * 仅调整提交的排序项，任一类型不存在时整批回滚
     *
     * @param items 类型排序项
     * @throws BusinessException 类型不存在
     */
    @Override
    @Transactional
    public void updateExperienceTypeOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            ExperienceType experienceType = BeanUtil.copyProperties(item, ExperienceType.class);
            boolean updated = updateById(experienceType);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.EXPERIENCE_TYPE_NOT_FOUND);
            }
        }
    }

    /**
     * 选中类型仍有关联经历时拒绝整批删除，隐藏经历也计入关联
     *
     * @param experienceTypeIds 类型 ID 列表
     * @throws BusinessException 仍有关联经历
     */
    @Override
    @Transactional
    public void deleteExperienceTypes(List<Long> experienceTypeIds) {
        Set<Long> uniqueIds = new LinkedHashSet<>(experienceTypeIds);
        boolean hasExperiences = experienceMapper.exists(Wrappers.<Experience>lambdaQuery()
                .in(Experience::getTypeId, uniqueIds));
        if (hasExperiences) {
            throw new BusinessException(409, "请先移走类型下的全部经历");
        }
        removeByIds(uniqueIds);
    }
}
