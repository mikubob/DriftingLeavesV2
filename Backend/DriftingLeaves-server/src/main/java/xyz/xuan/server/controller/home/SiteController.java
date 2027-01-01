package xyz.xuan.server.controller.home;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.home.SiteVO;
import xyz.xuan.server.service.SiteSettingService;

/**
 * 首页和博客共用的站点资料接口
 */
@RestController("homeSiteController")
@RequestMapping("/site")
@RequiredArgsConstructor
public class SiteController {

    private final SiteSettingService siteSettingService;

    /**
     * 查询网站、站长公开资料和互动入口状态
     *
     * @return 公开站点资料
     */
    @GetMapping
    public ResponseResult<SiteVO> getPublicSite() {
        return ResponseResult.ok(siteSettingService.getPublicSite());
    }
}
