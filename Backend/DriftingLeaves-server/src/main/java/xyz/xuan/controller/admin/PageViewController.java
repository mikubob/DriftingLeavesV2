package xyz.xuan.controller.admin;

import xyz.xuan.service.PageViewService;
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
