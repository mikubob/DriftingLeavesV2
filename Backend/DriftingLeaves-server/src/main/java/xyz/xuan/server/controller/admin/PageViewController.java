package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.PageViewService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问记录管理接口
 */
@RestController("adminPageViewController")
@RequestMapping("/admin/page-views")
@RequiredArgsConstructor
public class PageViewController {

    private final PageViewService pageViewService;
}
