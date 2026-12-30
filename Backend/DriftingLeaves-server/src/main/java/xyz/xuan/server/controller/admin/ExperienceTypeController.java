package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.ExperienceTypeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 经历类型管理接口
 */
@RestController
@RequestMapping("/admin/experience-types")
@RequiredArgsConstructor
public class ExperienceTypeController {

    private final ExperienceTypeService experienceTypeService;
}
