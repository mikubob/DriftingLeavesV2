package com.xuan.service.site.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.entity.site.CvExperience;
import com.xuan.mapper.site.ExperienceMapper;
import com.xuan.service.site.IExperienceService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.PublicExperienceVO;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Service;

/**
 * 简历经历服务实现类。
 */
@Service
public class ExperienceServiceImpl extends ServiceImpl<ExperienceMapper, CvExperience> implements IExperienceService {

    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().sanitizeUrls(true).build();
    private static final Safelist ALLOWED_HTML = Safelist.basicWithImages()
            .addTags("h1", "h2", "h3", "h4", "h5", "h6", "hr", "del")
            .removeProtocols("a", "href", "ftp", "mailto");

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
}
