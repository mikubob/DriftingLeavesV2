package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.site.ExperienceDTO;
import com.xuan.dto.site.ExperienceQueryDTO;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.mapper.site.ExperienceMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IExperienceService;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.ExperienceVO;
import com.xuan.vo.site.PublicExperienceVO;
import lombok.RequiredArgsConstructor;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;

/**
 * 简历经历服务实现类。
 */
@Service
@RequiredArgsConstructor
public class ExperienceServiceImpl implements IExperienceService {

    private static final int MAX_CONTENT_BYTES = 65535;
    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder()
            .sanitizeUrls(true)
            .build();
    private static final Safelist ALLOWED_HTML = Safelist.basicWithImages()
            .addTags("h1", "h2", "h3", "h4", "h5", "h6", "hr", "del")
            .removeProtocols("a", "href", "ftp", "mailto");

    private final ExperienceMapper experienceMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;

    /**
     * 分页查询简历站可展示的经历。
     *
     * @param publicExperienceQueryDTO 经历类型和分页参数
     * @return 仅含公开字段的经历分页结果
     */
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
        String html = RENDERER.render(PARSER.parse(experience.getContent()));
        String content = Jsoup.clean(html, "", ALLOWED_HTML, new Document.OutputSettings().prettyPrint(false));
        return PublicExperienceVO.builder()
                .experienceId(experience.getExperienceId())
                .experienceType(experience.getExperienceType())
                .title(experience.getTitle())
                .subtitle(experience.getSubtitle())
                .logoUrl(UrlUtil.publicImageUrl(experience.getLogoUrl()))
                .htmlContent(content)
                .startDate(experience.getStartDate())
                .endDate(experience.getEndDate())
                .sortOrder(experience.getSortOrder())
                .build();
    }

    /**
     * 按展示顺序查找后台简历经历。
     *
     * @param experienceQueryDTO 简历经历筛选条件和分页参数
     * @return 当前页的记录和总数
     */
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

    /**
     * 校验后新增简历经历。
     *
     * @param experienceDTO 简历经历表单
     * @return 含 ID 和维护时间的简历经历
     */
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

    /**
     * 按完整表单更新简历经历，允许清空可选字段。
     *
     * @param experienceId 简历经历 ID
     * @param experienceDTO 简历经历表单
     * @return 保存后的简历经历
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExperienceVO updateExperience(Long experienceId, ExperienceDTO experienceDTO) {
        // 1. 只更新已存在的记录，失效的 ID 不得创建新记录。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        checkExperienceIds(List.of(experienceId));
        checkExperience(experienceDTO);

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        int updated = experienceMapper.update(new CvExperience(), new LambdaUpdateWrapper<CvExperience>()
                .eq(CvExperience::getExperienceId, experienceId)
                .set(CvExperience::getExperienceType, experienceDTO.getExperienceType())
                .set(CvExperience::getTitle, experienceDTO.getTitle())
                .set(CvExperience::getSubtitle, experienceDTO.getSubtitle())
                .set(CvExperience::getLogoUrl, experienceDTO.getLogoUrl())
                .set(CvExperience::getContent, experienceDTO.getContent())
                .set(CvExperience::getStartDate, experienceDTO.getStartDate())
                .set(CvExperience::getEndDate, experienceDTO.getEndDate())
                .set(CvExperience::getSortOrder, experienceDTO.getSortOrder())
                .set(CvExperience::getStatus, experienceDTO.getStatus()));

        // 3. 驱动可能只返回变化行数。用最新提交的数据区分原值保存和记录已删除。
        if (updated == 0) {
            checkExperienceIds(List.of(experienceId));
        }
        return BeanUtil.copyProperties(experienceMapper.selectById(experienceId), ExperienceVO.class);
    }

    /**
     * 核齐整批目标后只更新状态有变化的记录。
     *
     * @param experienceIds 简历经历 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateExperienceStatus(List<Long> experienceIds, Integer status) {
        // 1. 任意一项不存在时整批拒绝。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        checkExperienceIds(experienceIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = experienceMapper.update(new CvExperience(), new LambdaUpdateWrapper<CvExperience>()
                .in(CvExperience::getExperienceId, experienceIds)
                .ne(CvExperience::getStatus, status)
                .set(CvExperience::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < experienceIds.size()) {
            checkExperienceIds(experienceIds);
        }
    }

    /**
     * 独立查询全部简历经历的顺序，避免返回正文。
     *
     * @return 按排序值和 ID 升序排列的全部记录
     */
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

    /**
     * 核对完整集合，再按提交顺序从 0 重排。
     *
     * @param experienceIds 全部简历经历的目标顺序
     */
    @Override
    @Transactional
    public void updateExperienceOrder(List<Long> experienceIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("cv:experience:update");
        List<Long> currentExperienceIds = experienceMapper.selectObjs(new LambdaQueryWrapper<CvExperience>()
                .select(CvExperience::getExperienceId));
        if (experienceIds.isEmpty() || currentExperienceIds.size() != experienceIds.size()
                || !new HashSet<>(experienceIds).containsAll(currentExperienceIds)) {
            throw new IllegalArgumentException("请提交全部简历经历的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        experienceMapper.updateExperienceOrder(experienceIds);
    }

    /**
     * 整批删除简历经历，保留文件库中的原图。
     *
     * @param experienceIds 所选简历经历 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteExperiences(List<Long> experienceIds) {
        // 1. 检查删除权限，确认所选简历经历全部存在。
        saTokenAuthorization.requireAdminAll("cv:experience:delete");
        checkExperienceIds(experienceIds);

        // 2. 核对后若有简历经历被其他请求删除，回滚本次已删除的记录。
        if (experienceMapper.deleteByIds(experienceIds) != experienceIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历经历不存在");
        }
    }

    /**
     * 核对所选记录，缺少任一项时中止写入。
     *
     * @param experienceIds 本次操作的简历经历 ID 列表
     */
    private void checkExperienceIds(List<Long> experienceIds) {
        if (experienceIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (experienceMapper.selectCount(new LambdaQueryWrapper<CvExperience>()
                .in(CvExperience::getExperienceId, experienceIds)) != experienceIds.size()) {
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
