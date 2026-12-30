package com.xuan.controller.admin;

import com.xuan.service.PageViewService;
import com.xuan.service.VisitorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分站统计接口
 */
@RestController
@RequestMapping("/admin/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final PageViewService pageViewService;
    private final VisitorService visitorService;
}
