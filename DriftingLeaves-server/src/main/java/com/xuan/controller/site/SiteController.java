package com.xuan.controller.site;

import com.xuan.annotation.RateLimit;
import com.xuan.resolver.SiteOriginResolver;
import com.xuan.result.Result;
import com.xuan.service.site.ISiteService;
import com.xuan.vo.site.SiteVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 三站公共资料接口。
 */
@Slf4j
@RestController
@RequestMapping("/site")
@RequiredArgsConstructor
public class SiteController {

    private final SiteOriginResolver siteOriginResolver;
    private final ISiteService siteService;

    /**
     * 查询当前站点的公共资料。
     *
     * @param request 当前请求
     * @return 站点设置、站长名片和公开社交链接
     */
    @GetMapping
    @RateLimit
    public Result<SiteVO> getSite(HttpServletRequest request) {
        String siteCode = siteOriginResolver.resolve(request);
        log.debug("查询公共资料，站点={}", siteCode);
        return Result.ok(siteService.getSite(siteCode));
    }
}
