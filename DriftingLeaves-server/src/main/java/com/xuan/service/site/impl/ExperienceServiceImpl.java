package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.site.ExperienceDTO;
import com.xuan.dto.site.ExperienceQueryDTO;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.mapper.site.ExperienceMapper;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IExperienceService;
import com.xuan.utils.LikeUtils;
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
public class ExperienceServiceImpl extends ServiceImpl<ExperienceMapper, CvExperience>
        implements IExperienceService {

    private static final int MAX_CONTENT_BYTES = 65535;
    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().sanitizeUrls(true).build();
    private static final Safelist ALLOWED_HTML = Safelist.basicWithImages()
            .addTags("h1", "h2", "h3", "h4", "h5", "h6", "hr", "del")
            .removeProtocols("a", "href", "ftp", "mailto");

    private final SiteAccess siteAccess;
    private final IFileService fileService;

    /**
     * 分页查询简历站可展示的经历。
     *
     * @param queryDTO 经历类型和分页参数
     * @return 仅含公开字段的经历分页结果
     */
    @Override
    public Page<PublicExperienceVO> publicList(PublicExperienceQueryDTO queryDTO) {
        // 1. 分页插件按相同的展示状态和经历类型统计总数、查询当前页。
        Integer type = queryDTO.getExperienceType();
        Page<CvExperience> page = lambdaQuery()
                .select(CvExperience::getExperienceId, CvExperience::getExperienceType, CvExperience::getTitle,
                        CvExperience::getSubtitle, CvExperience::getLogoUrl, CvExperience::getContent,
                        CvExperience::getStartDate, CvExperience::getEndDate, CvExperience::getSortOrder)
                .eq(CvExperience::getStatus, 1)
                .eq(type != null, CvExperience::getExperienceType, type)
                .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId)
                .page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()));

        // 2. 仅渲染当前页的正文，保留筛选后的分页信息。
        Page<PublicExperienceVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toPublicExperience).toList());
        return result;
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
     * @param queryDTO 简历经历筛选条件和分页参数
     * @return 当前页的记录和总数
     */
    @Override
    public Page<ExperienceVO> list(ExperienceQueryDTO queryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        siteAccess.checkAll("cv:experience:query");
        String keyword = LikeUtils.escape(queryDTO.getKeyword());
        LambdaQueryWrapper<CvExperience> query = new LambdaQueryWrapper<CvExperience>()
                .eq(queryDTO.getId() != null, CvExperience::getExperienceId, queryDTO.getId())
                .eq(queryDTO.getStatus() != null, CvExperience::getStatus, queryDTO.getStatus())
                .eq(queryDTO.getExperienceType() != null, CvExperience::getExperienceType, queryDTO.getExperienceType())
                .like(keyword != null, CvExperience::getTitle, keyword)
                .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId);

        // 2. 分页统计和记录共用筛选条件，完整排序另行读取。
        Page<CvExperience> page = page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()), query);
        Page<ExperienceVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(BeanUtil.copyToList(page.getRecords(), ExperienceVO.class));
        return result;
    }

    /**
     * 校验后新增简历经历。
     *
     * @param form 简历经历表单
     * @return 含 ID 和维护时间的简历经历
     */
    @Override
    @Transactional
    public ExperienceVO create(ExperienceDTO form) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        siteAccess.checkAll("cv:experience:create");
        checkExperience(form);

        // 2. 保存后返回生成的主键和维护时间。
        CvExperience experience = BeanUtil.copyProperties(form, CvExperience.class);
        save(experience);
        return BeanUtil.copyProperties(experience, ExperienceVO.class);
    }

    /**
     * 按完整表单更新简历经历，允许清空可选字段。
     *
     * @param experienceId 简历经历 ID
     * @param form 简历经历表单
     * @return 保存后的简历经历
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExperienceVO update(Long experienceId, ExperienceDTO form) {
        // 1. 只更新已存在的记录，失效的 ID 不得创建新记录。
        siteAccess.checkAll("cv:experience:update");
        checkIds(List.of(experienceId));
        checkExperience(form);

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        int updated = baseMapper.update(new CvExperience(), new LambdaUpdateWrapper<CvExperience>()
                .eq(CvExperience::getExperienceId, experienceId)
                .set(CvExperience::getExperienceType, form.getExperienceType())
                .set(CvExperience::getTitle, form.getTitle())
                .set(CvExperience::getSubtitle, form.getSubtitle())
                .set(CvExperience::getLogoUrl, form.getLogoUrl())
                .set(CvExperience::getContent, form.getContent())
                .set(CvExperience::getStartDate, form.getStartDate())
                .set(CvExperience::getEndDate, form.getEndDate())
                .set(CvExperience::getSortOrder, form.getSortOrder())
                .set(CvExperience::getStatus, form.getStatus()));
        // 3. 驱动可能只返回变化行数。用最新提交的数据区分原值保存和记录已删除。
        if (updated == 0) {
            checkIds(List.of(experienceId));
        }
        return BeanUtil.copyProperties(getById(experienceId), ExperienceVO.class);
    }

    /**
     * 核齐整批目标后只更新状态有变化的记录。
     *
     * @param ids 简历经历 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeStatus(List<Long> ids, Integer status) {
        // 1. 任意一项不存在时整批拒绝。
        siteAccess.checkAll("cv:experience:update");
        checkIds(ids);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = baseMapper.update(new CvExperience(), new LambdaUpdateWrapper<CvExperience>()
                .in(CvExperience::getExperienceId, ids)
                .ne(CvExperience::getStatus, status)
                .set(CvExperience::getStatus, status));
        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < ids.size()) {
            checkIds(ids);
        }
    }

    /**
     * 独立查询全部简历经历的顺序，避免返回正文。
     *
     * @return 按排序值和 ID 升序排列的全部记录
     */
    @Override
    public List<OrderItemVO> order() {
        siteAccess.checkAll("cv:experience:query", "cv:experience:update");
        return lambdaQuery().select(CvExperience::getExperienceId, CvExperience::getTitle, CvExperience::getSortOrder)
                .orderByAsc(CvExperience::getSortOrder, CvExperience::getExperienceId)
                .list().stream()
                .map(item -> new OrderItemVO(item.getExperienceId(), item.getTitle(), item.getSortOrder()))
                .toList();
    }

    /**
     * 核对完整集合，再按提交顺序从 0 重排。
     *
     * @param ids 全部简历经历的目标顺序
     */
    @Override
    @Transactional
    public void reorder(List<Long> ids) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        siteAccess.checkAll("cv:experience:update");
        List<Long> current = baseMapper.selectObjs(new LambdaQueryWrapper<CvExperience>()
                .select(CvExperience::getExperienceId));
        if (ids.isEmpty() || current.size() != ids.size() || !new HashSet<>(ids).containsAll(current)) {
            throw new IllegalArgumentException("请提交全部简历经历的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        baseMapper.updateOrder(ids);
    }

    /**
     * 整批删除简历经历，保留文件库中的原图。
     *
     * @param ids 所选简历经历 ID 列表
     */
    @Override
    @Transactional
    public void delete(List<Long> ids) {
        siteAccess.checkAll("cv:experience:delete");
        checkIds(ids);
        removeByIds(ids);
    }

    /**
     * 核对所选记录，缺少任一项时中止写入。
     *
     * @param ids 本次操作的简历经历 ID 列表
     */
    private void checkIds(List<Long> ids) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (lambdaQuery().in(CvExperience::getExperienceId, ids).count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历经历不存在");
        }
    }

    /**
     * 按数据库 TEXT 的字节上限校验原文，结束日期为空表示至今。
     *
     * @param form 经历表单
     */
    private void checkExperience(ExperienceDTO form) {
        if (form.getEndDate() != null && form.getEndDate().isBefore(form.getStartDate())) {
            throw new IllegalArgumentException("结束日期不能早于开始日期");
        }
        if (form.getContent().getBytes(StandardCharsets.UTF_8).length > MAX_CONTENT_BYTES) {
            throw new IllegalArgumentException("经历正文超过 65535 字节");
        }
        fileService.checkPublicImage(form.getLogoUrl());
    }
}
