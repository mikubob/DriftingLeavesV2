package xyz.xuan.server.controller.home;

import xyz.xuan.server.service.PageViewService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 页面访问上报接口
 */
@RestController("homePageViewController")
@RequestMapping("/page-views")
@RequiredArgsConstructor
public class PageViewController {

    private final PageViewService pageViewService;
}
