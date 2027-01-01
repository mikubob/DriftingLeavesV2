package xyz.xuan.server.controller.home;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.home.PublicSocialLinkVO;
import xyz.xuan.server.service.SocialLinkService;

import java.util.List;

/**
 * 首页、博客和简历共用的社交链接接口
 */
@RestController("homeSocialLinkController")
@RequestMapping("/social-links")
@RequiredArgsConstructor
public class SocialLinkController {

    private final SocialLinkService socialLinkService;

    /**
     * 按展示顺序查询站长公开的联系方式
     *
     * @return 可见社交链接列表
     */
    @GetMapping
    public ResponseResult<List<PublicSocialLinkVO>> getPublicSocialLinks() {
        return ResponseResult.ok(socialLinkService.getPublicSocialLinks());
    }
}
