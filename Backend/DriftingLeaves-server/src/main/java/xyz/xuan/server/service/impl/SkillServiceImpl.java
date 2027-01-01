package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.admin.SkillDTO;
import xyz.xuan.pojo.dto.admin.SkillQueryDTO;
import xyz.xuan.pojo.entity.Skill;
import xyz.xuan.pojo.entity.SkillGroup;
import xyz.xuan.pojo.enums.IconTypeEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.SkillVO;
import xyz.xuan.pojo.vo.cv.PublicSkillGroupVO;
import xyz.xuan.pojo.vo.cv.PublicSkillVO;
import xyz.xuan.server.mapper.SkillMapper;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.SkillGroupService;
import xyz.xuan.server.service.SkillService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 维护技能资料、组内顺序和简历展示范围
 */
@Service("skillService")
@RequiredArgsConstructor
public class SkillServiceImpl extends ServiceImpl<SkillMapper, Skill> implements SkillService {

    private final SkillMapper skillMapper;
    private final SkillGroupService skillGroupService;
    private final FileRecordService fileRecordService;

    /**
     * 按技能名称原文搜索，叠加分组和显隐条件
     *
     * @param skillQueryDTO 分页和筛选条件
     * @return 后台技能分页结果
     */
    @Override
    public PageResult<SkillVO> getSkillPage(SkillQueryDTO skillQueryDTO) {
        String keyword = skillQueryDTO.getLikeKeyword();
        Long groupId = skillQueryDTO.getGroupId();
        Integer isVisible = skillQueryDTO.getIsVisible();
        Page<Skill> page = new Page<>(skillQueryDTO.getPageNum(), skillQueryDTO.getPageSize());
        lambdaQuery()
                .like(!keyword.isEmpty(), Skill::getName, keyword)
                .eq(groupId != null, Skill::getGroupId, groupId)
                .eq(isVisible != null, Skill::getIsVisible, isVisible)
                .orderByAsc(Skill::getOrderNum, Skill::getId)
                .page(page);
        List<SkillVO> skills = BeanUtil.copyToList(page.getRecords(), SkillVO.class);
        List<String> icons = skills.stream()
                .filter(skill -> skill.getIconType() == IconTypeEnum.CUSTOM.getCode())
                .map(SkillVO::getIcon)
                .toList();
        Map<String, String> iconUrls = fileRecordService.getImageUrls(icons);
        for (SkillVO skill : skills) {
            if (skill.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
                skill.setIconUrl(iconUrls.get(skill.getIcon()));
            }
        }
        return new PageResult<>(page.getTotal(), skills);
    }

    /**
     * 读取技能表单，自定义图标另附预览地址
     *
     * @param skillId 技能 ID
     * @return 后台技能详情
     * @throws BusinessException 技能不存在
     */
    @Override
    public SkillVO getSkillDetail(Long skillId) {
        Skill skill = getById(skillId);
        if (skill == null) {
            throw new BusinessException(404, MessageConstants.SKILL_NOT_FOUND);
        }
        SkillVO detail = BeanUtil.copyProperties(skill, SkillVO.class);
        if (skill.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
            detail.setIconUrl(fileRecordService.getImageUrl(skill.getIcon()));
        }
        return detail;
    }

    /**
     * 按分组返回可见技能，保留内置图标名称，将自定义图标批量替换为签名地址
     *
     * @return 有可见技能的分组
     */
    @Override
    public List<PublicSkillGroupVO> getPublicSkills() {
        List<PublicSkillGroupVO> groups = skillMapper.selectPublicSkills();
        List<PublicSkillVO> customIcons = groups.stream()
                .flatMap(group -> group.getSkills().stream())
                .filter(skill -> skill.getIconType() == IconTypeEnum.CUSTOM.getCode())
                .toList();
        List<String> icons = customIcons.stream().map(PublicSkillVO::getIcon).toList();
        Map<String, String> iconUrls = fileRecordService.getImageUrls(icons);
        for (PublicSkillVO skill : customIcons) {
            skill.setIcon(iconUrls.get(skill.getIcon()));
        }
        return groups;
    }

    /**
     * 新增技能，使用默认显示状态和组内顺序
     *
     * @param skillDTO 技能表单
     * @return 新增技能 ID
     * @throws BusinessException 分组不存在、图片引用无效或保存失败
     */
    @Override
    public Long addSkill(SkillDTO skillDTO) {
        Skill skill = buildSkill(skillDTO, null);
        boolean saved = save(skill);
        if (!saved) {
            throw new BusinessException(500, "技能保存失败");
        }
        return skill.getId();
    }

    /**
     * 更新完整表单，保留显示状态和排序，允许换组和清空说明
     *
     * @param skillId  技能 ID
     * @param skillDTO 技能表单
     * @throws BusinessException 技能或分组不存在、图片引用无效
     */
    @Override
    public void updateSkill(Long skillId, SkillDTO skillDTO) {
        Skill current = getById(skillId);
        if (current == null) {
            throw new BusinessException(404, MessageConstants.SKILL_NOT_FOUND);
        }
        Skill skill = buildSkill(skillDTO, current);
        boolean updated = lambdaUpdate()
                .eq(Skill::getId, skillId)
                .set(Skill::getGroupId, skill.getGroupId())
                .set(Skill::getName, skill.getName())
                .set(Skill::getDescription, skill.getDescription())
                .set(Skill::getProficiency, skill.getProficiency())
                .set(Skill::getIconType, skill.getIconType())
                .set(Skill::getIcon, skill.getIcon())
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.SKILL_NOT_FOUND);
        }
    }

    /**
     * 核对分组和新选图片的登记用途，编辑时可保留已删除文件的原键
     *
     * @param skillDTO 技能表单
     * @param current  原技能，新增时为空
     * @return 待保存的技能
     * @throws BusinessException 分组不存在或图片引用无效
     */
    private Skill buildSkill(SkillDTO skillDTO, Skill current) {
        SkillGroup skillGroup = skillGroupService.getById(skillDTO.getGroupId());
        if (skillGroup == null) {
            throw new BusinessException(404, MessageConstants.SKILL_GROUP_NOT_FOUND);
        }

        Skill skill = BeanUtil.copyProperties(skillDTO, Skill.class);
        skill.setName(skill.getName().strip());
        skill.setDescription(StrUtil.trimToNull(skill.getDescription()));
        skill.setIcon(skill.getIcon().strip());
        if (skill.getIconType() == IconTypeEnum.BUILT_IN.getCode()) {
            return skill;
        }
        if (current != null && current.getIconType().equals(skill.getIconType())
                && current.getIcon().equals(skill.getIcon())) {
            return skill;
        }
        boolean iconValid = fileRecordService.hasImages(Map.of(UploadEnum.SKILL_ICON, skill.getIcon()));
        if (!iconValid) {
            throw new BusinessException(400, "图片引用无效");
        }
        return skill;
    }

    /**
     * 只更新提交的排序项，任一技能不存在时整批回滚
     *
     * @param items 技能排序项
     * @throws BusinessException 技能不存在
     */
    @Override
    @Transactional
    public void updateSkillOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            Skill skill = BeanUtil.copyProperties(item, Skill.class);
            boolean updated = updateById(skill);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.SKILL_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时回滚
     *
     * @param skillIds  技能 ID 列表
     * @param isVisible 0 隐藏，1 显示
     * @throws BusinessException 技能不存在
     */
    @Override
    @Transactional
    public void updateSkillVisibility(List<Long> skillIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(skillIds);
        Skill skill = Skill.builder().isVisible(isVisible).build();
        int updated = skillMapper.update(skill, Wrappers.<Skill>lambdaUpdate()
                .in(Skill::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.SKILL_NOT_FOUND);
        }
    }

    /**
     * 删除指定技能，跳过缺失记录并保留已上传文件
     *
     * @param skillIds 技能 ID 列表
     */
    @Override
    public void deleteSkills(List<Long> skillIds) {
        removeByIds(new LinkedHashSet<>(skillIds));
    }
}
