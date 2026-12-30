package xyz.xuan.server.controller.cv;

import xyz.xuan.server.service.ExperienceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 简历经历接口
 */
@RestController("cvExperienceController")
@RequestMapping("/cv/experiences")
@RequiredArgsConstructor
public class ExperienceController {

    private final ExperienceService experienceService;
}
