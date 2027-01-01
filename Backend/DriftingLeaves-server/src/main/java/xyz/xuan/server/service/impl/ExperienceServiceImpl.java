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
import xyz.xuan.common.utils.MarkdownUtils;
import xyz.xuan.pojo.dto.admin.ExperienceDTO;
import xyz.xuan.pojo.dto.admin.ExperienceQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Experience;
import xyz.xuan.pojo.entity.ExperienceType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.ExperienceDetailVO;
import xyz.xuan.pojo.vo.admin.ExperienceListVO;
import xyz.xuan.pojo.vo.cv.PublicExperienceTypeVO;
import xyz.xuan.pojo.vo.cv.PublicExperienceVO;
import xyz.xuan.server.mapper.ExperienceMapper;
import xyz.xuan.server.service.ExperienceService;
import xyz.xuan.server.service.ExperienceTypeService;
import xyz.xuan.server.service.FileRecordService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 维护经历资料、类型内顺序和简历展示范围
 */
@Service("experienceService")
@RequiredArgsConstructor
public class ExperienceServiceImpl extends ServiceImpl<ExperienceMapper, Experience> implements ExperienceService {

    private final ExperienceMapper experienceMapper;
    private final ExperienceTypeService experienceTypeService;
    private final FileRecordService fileRecordService;

    /**
     * 按标题或副标题原文搜索，叠加类型和显隐条件，列表不读取详情
     *
     * @param experienceQueryDTO 分页和筛选条件
     * @return 后台经历分页结果
     */
    @Override
    public PageResult<ExperienceListVO> getExperiencePage(ExperienceQueryDTO experienceQueryDTO) {
        String keyword = experienceQueryDTO.getLikeKeyword();
        Long typeId = experienceQueryDTO.getTypeId();
        Integer isVisible = experienceQueryDTO.getIsVisible();
        Page<Experience> page = new Page<>(experienceQueryDTO.getPageNum(), experienceQueryDTO.getPageSize());
        lambdaQuery()
                .select(Experience::getId, Experience::getTypeId, Experience::getTitle, Experience::getSubtitle,
                        Experience::getLogo, Experience::getExternalUrl, Experience::getStartDate, Experience::getEndDate,
                        Experience::getOrderNum, Experience::getIsVisible, Experience::getCreateTime, Experience::getUpdateTime)
                .and(!keyword.isEmpty(), query -> query.like(Experience::getTitle, keyword)
                        .or().like(Experience::getSubtitle, keyword))
                .eq(typeId != null, Experience::getTypeId, typeId)
                .eq(isVisible != null, Experience::getIsVisible, isVisible)
                .orderByAsc(Experience::getOrderNum, Experience::getId)
                .page(page);
        List<ExperienceListVO> experiences = BeanUtil.copyToList(page.getRecords(), ExperienceListVO.class);
        List<String> logos = experiences.stream().map(ExperienceListVO::getLogo).filter(Objects::nonNull).toList();
        Map<String, String> logoUrls = fileRecordService.getImageUrls(logos);
        for (ExperienceListVO experience : experiences) {
            if (experience.getLogo() != null) {
                experience.setLogoUrl(logoUrls.get(experience.getLogo()));
            }
        }
        return new PageResult<>(page.getTotal(), experiences);
    }

    /**
     * 读取编辑用的 Markdown 原文和 Logo 预览地址
     *
     * @param experienceId 经历 ID
     * @return 后台经历详情
     * @throws BusinessException 经历不存在
     */
    @Override
    public ExperienceDetailVO getExperienceDetail(Long experienceId) {
        Experience experience = getById(experienceId);
        if (experience == null) {
            throw new BusinessException(404, MessageConstants.EXPERIENCE_NOT_FOUND);
        }
        ExperienceDetailVO detail = BeanUtil.copyProperties(experience, ExperienceDetailVO.class);
        detail.setLogoUrl(fileRecordService.getImageUrl(experience.getLogo()));
        return detail;
    }

    /**
     * 按类型查询可见经历，批量将 Logo 对象键替换为签名地址
     *
     * @return 公开经历和过滤后的 HTML 详情
     */
    @Override
    public List<PublicExperienceTypeVO> getPublicExperiences() {
        List<PublicExperienceTypeVO> types = experienceMapper.selectPublicExperiences();
        List<PublicExperienceVO> withLogo = types.stream()
                .flatMap(type -> type.getExperiences().stream())
                .filter(experience -> experience.getLogo() != null)
                .toList();
        List<String> logos = withLogo.stream().map(PublicExperienceVO::getLogo).toList();
        Map<String, String> logoUrls = fileRecordService.getImageUrls(logos);
        for (PublicExperienceVO experience : withLogo) {
            experience.setLogo(logoUrls.get(experience.getLogo()));
        }
        return types;
    }

    /**
     * 新增经历，使用默认显示状态和组内顺序
     *
     * @param experienceDTO 经历表单
     * @return 新增经历 ID
     * @throws BusinessException 类型不存在、图片引用无效或保存失败
     */
    @Override
    public Long addExperience(ExperienceDTO experienceDTO) {
        Experience experience = buildExperience(experienceDTO, null);
        boolean saved = save(experience);
        if (!saved) {
            throw new BusinessException(500, "经历保存失败");
        }
        return experience.getId();
    }

    /**
     * 更新完整表单，保留显示状态和排序，允许清空结束日期及详情
     *
     * @param experienceId  经历 ID
     * @param experienceDTO 经历表单
     * @throws BusinessException 经历或类型不存在、图片引用无效
     */
    @Override
    public void updateExperience(Long experienceId, ExperienceDTO experienceDTO) {
        Experience current = lambdaQuery()
                .select(Experience::getId, Experience::getLogo)
                .eq(Experience::getId, experienceId)
                .one();
        if (current == null) {
            throw new BusinessException(404, MessageConstants.EXPERIENCE_NOT_FOUND);
        }
        Experience experience = buildExperience(experienceDTO, current.getLogo());
        boolean updated = lambdaUpdate()
                .eq(Experience::getId, experienceId)
                .set(Experience::getTypeId, experience.getTypeId())
                .set(Experience::getTitle, experience.getTitle())
                .set(Experience::getSubtitle, experience.getSubtitle())
                .set(Experience::getLogo, experience.getLogo())
                .set(Experience::getExternalUrl, experience.getExternalUrl())
                .set(Experience::getStartDate, experience.getStartDate())
                .set(Experience::getEndDate, experience.getEndDate())
                .set(Experience::getContentMd, experience.getContentMd())
                .set(Experience::getContentHtml, experience.getContentHtml())
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.EXPERIENCE_NOT_FOUND);
        }
    }

    /**
     * 核对类型和新选 Logo 的登记用途，保留 Markdown 排版并生成安全 HTML
     *
     * @param experienceDTO 经历表单
     * @param currentLogo   原 Logo 对象键，新增时为空
     * @return 待保存的经历
     * @throws BusinessException 类型不存在或图片引用无效
     */
    private Experience buildExperience(ExperienceDTO experienceDTO, String currentLogo) {
        ExperienceType experienceType = experienceTypeService.getById(experienceDTO.getTypeId());
        if (experienceType == null) {
            throw new BusinessException(404, MessageConstants.EXPERIENCE_TYPE_NOT_FOUND);
        }
        String logo = StrUtil.trimToNull(experienceDTO.getLogo());
        if (logo != null && !logo.equals(currentLogo)) {
            boolean logoValid = fileRecordService.hasImages(Map.of(UploadEnum.EXPERIENCE_LOGO, logo));
            if (!logoValid) {
                throw new BusinessException(400, "图片引用无效");
            }
        }

        Experience experience = BeanUtil.copyProperties(experienceDTO, Experience.class);
        experience.setTitle(experience.getTitle().strip());
        experience.setSubtitle(StrUtil.trimToNull(experience.getSubtitle()));
        experience.setExternalUrl(StrUtil.trimToNull(experience.getExternalUrl()));
        experience.setLogo(logo);
        if (StrUtil.isBlank(experience.getContentMd())) {
            experience.setContentMd(null);
        } else {
            experience.setContentHtml(MarkdownUtils.toHtml(experience.getContentMd()));
        }
        return experience;
    }

    /**
     * 只更新提交的排序项，任一经历不存在时整批回滚
     *
     * @param items 经历排序项
     * @throws BusinessException 经历不存在
     */
    @Override
    @Transactional
    public void updateExperienceOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            Experience experience = BeanUtil.copyProperties(item, Experience.class);
            boolean updated = updateById(experience);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.EXPERIENCE_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时回滚
     *
     * @param experienceIds 经历 ID 列表
     * @param isVisible     0 隐藏，1 显示
     * @throws BusinessException 经历不存在
     */
    @Override
    @Transactional
    public void updateExperienceVisibility(List<Long> experienceIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(experienceIds);
        Experience experience = Experience.builder().isVisible(isVisible).build();
        int updated = experienceMapper.update(experience, Wrappers.<Experience>lambdaUpdate()
                .in(Experience::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.EXPERIENCE_NOT_FOUND);
        }
    }

    /**
     * 删除指定经历，跳过缺失记录并保留已上传文件
     *
     * @param experienceIds 经历 ID 列表
     */
    @Override
    public void deleteExperiences(List<Long> experienceIds) {
        removeByIds(new LinkedHashSet<>(experienceIds));
    }
}
