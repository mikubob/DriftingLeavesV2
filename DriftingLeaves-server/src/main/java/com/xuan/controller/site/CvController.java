package com.xuan.controller.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.RateLimit;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.dto.site.PublicExperienceQueryDTO;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.result.Result;
import com.xuan.service.site.IExperienceService;
import com.xuan.service.site.ISkillService;
import com.xuan.vo.site.PublicExperienceVO;
import com.xuan.vo.site.PublicSkillVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开简历接口。
 */
@Slf4j
@RestController
@RequestMapping("/cv")
@RequiredArgsConstructor
public class CvController {

    private final SiteOriginResolver siteOriginResolver;
    private final IExperienceService experienceService;
    private final ISkillService skillService;

    /**
     * 分页查询公开经历。
     *
     * @param queryDTO 经历类型和分页参数
     * @param request 当前请求
     * @return 经历分页结果
     */
    @GetMapping("/experiences")
    @RateLimit
    public Result<Page<PublicExperienceVO>> experiences(@Valid @ModelAttribute PublicExperienceQueryDTO queryDTO,
                                                        HttpServletRequest request) {
        siteOriginResolver.checkSource(request, "cv");
        log.debug("分页查询公开经历，类型={}，页码={}，每页条数={}",
                queryDTO.getExperienceType(), queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(experienceService.publicList(queryDTO));
    }

    /**
     * 分页查询公开技能。
     *
     * @param queryDTO 分页参数
     * @param request 当前请求
     * @return 技能分页结果
     */
    @GetMapping("/skills")
    @RateLimit
    public Result<Page<PublicSkillVO>> skills(@Valid @ModelAttribute PageQueryDTO queryDTO,
                                              HttpServletRequest request) {
        siteOriginResolver.checkSource(request, "cv");
        log.debug("分页查询公开技能，页码={}，每页条数={}", queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(skillService.publicList(queryDTO));
    }
}
