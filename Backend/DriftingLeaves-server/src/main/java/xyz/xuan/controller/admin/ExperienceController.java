package xyz.xuan.controller.admin;

import xyz.xuan.service.ExperienceService;
import xyz.xuan.service.FileRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 经历管理接口
 */
@RestController("adminExperienceController")
@RequestMapping("/admin/experiences")
@RequiredArgsConstructor
public class ExperienceController {

    private final ExperienceService experienceService;
    private final FileRecordService fileRecordService;
}
