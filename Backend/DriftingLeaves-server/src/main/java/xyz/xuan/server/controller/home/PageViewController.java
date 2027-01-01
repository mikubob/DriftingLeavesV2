package xyz.xuan.server.controller.home;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.server.service.PageViewService;

/**
 * 页面访问上报接口
 */
@RestController("homePageViewController")
@RequestMapping("/page-views")
@RequiredArgsConstructor
public class PageViewController {

    private final PageViewService pageViewService;

    /**
     * 记录一次普通页面访问
     *
     * @param pageViewDTO 访客和页面信息
     * @return 上报结果
     */
    @PostMapping
    public ResponseResult<Void> recordPageView(@Valid @RequestBody PageViewDTO pageViewDTO) {
        pageViewService.recordPageView(pageViewDTO, null);
        return ResponseResult.ok();
    }
}
