package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.ExperienceDTO;
import com.xuan.dto.ExperienceQueryDTO;
import com.xuan.dto.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.mapper.site.ExperienceMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IExperienceService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.MarkdownUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.ExperienceVO;
import com.xuan.vo.site.PublicExperienceVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 简历经历服务实现类。
 */
@Service
@RequiredArgsConstructor
public class ExperienceServiceImpl implements IExperienceService {

    private static final int MAX_CONTENT_BYTES = 65535;

    private final ExperienceMapper experienceMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;

    @Override
    public IPage<PublicExperienceVO> pagePublicExperiences(PublicExperienceQueryDTO publicExperienceQueryDTO) {
        // 1. 分页插件按相同的展示状态和经历类型统计总数、查询当前页。
        Integer type = publicExperienceQueryDTO.getExperienceType();
        Page<CvExperience> page = experienceMapper.selectPage(
                new Page<>(publicExperienceQueryDTO.getPage(), publicExperienceQueryDTO.getPageSize()),
                new LambdaQueryWrapper<CvExperience>()
                    .select(CvExperience::getExperienceId, CvExperience::getExperienceType, CvExperience::getTitle,
                            CvExperience::getSubtitle, CvExperience::getLogoUrl, CvExperience::getContent,
                            CvExperience::getStartDate, CvExperience::getEndDate, CvExperience::getSortOrder)
                    .eq(CvExperience::getStatus, 1)
                    .eq(type != null, CvExperience::getExperienceType, type)
                    .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId));

        // 2. 仅渲染当前页的正文，保留筛选后的分页信息。
        return page.convert(this::toPublicExperience);
    }

    /**
     * 渲染 Markdown 后按白名单过滤标签、属性和链接协议。
     *
     * @param experience 已启用的经历
     * @return 不含原文和维护信息的公开经历
     */
    private PublicExperienceVO toPublicExperience(CvExperience experience) {
        PublicExperienceVO item = BeanUtil.copyProperties(experience, PublicExperienceVO.class);
        item.setLogoUrl(UrlUtil.publicImageUrl(experience.getLogoUrl()));
        item.setHtmlContent(MarkdownUtil.renderExperience(experience.getContent()));
        return item;
    }

    @Override
    public IPage<ExperienceVO> pageExperiences(ExperienceQueryDTO experienceQueryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        saTokenAuthorization.requireAdminAll("cv:experience:query");
        String keyword = LikeUtil.escape(experienceQueryDTO.getKeyword());
        Long experienceId = experienceQueryDTO.getId();
        Integer experienceType = experienceQueryDTO.getExperienceType();
        LambdaQueryWrapper<CvExperience> query = new LambdaQueryWrapper<CvExperience>()
                .eq(experienceId != null, CvExperience::getExperienceId, experienceId)
                .eq(experienceQueryDTO.getStatus() != null, CvExperience::getStatus, experienceQueryDTO.getStatus())
                .eq(experienceType != null, CvExperience::getExperienceType, experienceType)
                .like(keyword != null, CvExperience::getTitle, keyword)
                .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId);

        // 2. 分页统计和记录共用筛选条件，完整排序另行读取。
        Page<CvExperience> page = experienceMapper.selectPage(
                new Page<>(experienceQueryDTO.getPage(), experienceQueryDTO.getPageSize()), query);
        return page.convert(experience -> BeanUtil.copyProperties(experience, ExperienceVO.class));
    }

    @Override
    @Transactional
    public ExperienceVO addExperience(ExperienceDTO experienceDTO) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        saTokenAuthorization.requireAdminAll("cv:experience:create");
        checkExperience(experienceDTO);

        // 2. 保存后返回生成的主键和维护时间。
        CvExperience experience = BeanUtil.copyProperties(experienceDTO, CvExperience.class);
        experienceMapper.insert(experience);
        return BeanUtil.copyProperties(experience, ExperienceVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExperienceVO updateExperience(Long experienceId, ExperienceDTO experienceDTO) {
        // 1. 先检查权限和表单，目标是否存在由更新后回读判断。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        checkExperience(experienceDTO);

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        CvExperience changes = BeanUtil.copyProperties(experienceDTO, CvExperience.class);
        experienceMapper.update(changes, new LambdaUpdateWrapper<CvExperience>()
                .eq(CvExperience::getExperienceId, experienceId)
                .set(changes.getSubtitle() == null, CvExperience::getSubtitle, null)
                .set(changes.getLogoUrl() == null, CvExperience::getLogoUrl, null)
                .set(changes.getEndDate() == null, CvExperience::getEndDate, null));

        // 3. 原值保存也可能影响零行，直接用回读结果判断记录是否还在。
        CvExperience experience = experienceMapper.selectById(experienceId);
        if (experience == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历经历不存在");
        }
        return BeanUtil.copyProperties(experience, ExperienceVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateExperienceStatus(List<Long> experienceIds, Integer status) {
        // 1. 核对操作权限，空列表不执行更新。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        IdUtil.requireIds(experienceIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = experienceMapper.update(new CvExperience(), new LambdaUpdateWrapper<CvExperience>()
                .in(CvExperience::getExperienceId, experienceIds)
                .ne(CvExperience::getStatus, status)
                .set(CvExperience::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < experienceIds.size() && experienceMapper.selectCount(new LambdaQueryWrapper<CvExperience>()
                .in(CvExperience::getExperienceId, experienceIds)) != experienceIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历经历不存在");
        }
    }

    @Override
    public List<OrderItemVO> getExperienceOrder() {
        saTokenAuthorization.requireAdminAll("cv:experience:query", "cv:experience:update");
        return experienceMapper.selectList(new LambdaQueryWrapper<CvExperience>()
                        .select(CvExperience::getExperienceId, CvExperience::getTitle, CvExperience::getSortOrder)
                        .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId))
                .stream()
                .map(item -> new OrderItemVO(item.getExperienceId(), item.getTitle(), item.getSortOrder()))
                .toList();
    }

    @Override
    @Transactional
    public void updateExperienceOrder(List<Long> experienceIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        List<Long> currentExperienceIds = experienceMapper.selectObjs(new LambdaQueryWrapper<CvExperience>()
                .select(CvExperience::getExperienceId));
        if (!IdUtil.isCompleteOrder(experienceIds, currentExperienceIds)) {
            throw new IllegalArgumentException("请提交全部简历经历的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        experienceMapper.updateExperienceOrder(experienceIds);
    }

    @Override
    @Transactional
    public void batchDeleteExperiences(List<Long> experienceIds) {
        // 1. 先核对删除权限，空列表不执行删除。
        saTokenAuthorization.requireAdminAll("cv:experience:delete");
        IdUtil.requireIds(experienceIds);

        // 2. 用实际删除行数核齐整批，缺少任一项时回滚。
        if (experienceMapper.deleteByIds(experienceIds) != experienceIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历经历不存在");
        }
    }

    /**
     * 按数据库 TEXT 的字节上限校验原文，结束日期为空表示至今。
     *
     * @param experienceDTO 经历表单
     */
    private void checkExperience(ExperienceDTO experienceDTO) {
        if (experienceDTO.getEndDate() != null && experienceDTO.getEndDate().isBefore(experienceDTO.getStartDate())) {
            throw new IllegalArgumentException("结束日期不能早于开始日期");
        }
        if (experienceDTO.getContent().getBytes(StandardCharsets.UTF_8).length > MAX_CONTENT_BYTES) {
            throw new IllegalArgumentException("经历正文超过 65535 字节");
        }
        fileService.checkPublicImage(experienceDTO.getLogoUrl());
    }
}
