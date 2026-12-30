package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.SkillService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 技能管理接口
 */
@RestController("adminSkillController")
@RequestMapping("/admin/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;
    private final FileRecordService fileRecordService;
}
