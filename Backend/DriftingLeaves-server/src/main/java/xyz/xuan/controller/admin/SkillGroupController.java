package xyz.xuan.controller.admin;

import xyz.xuan.service.SkillGroupService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 技能分组管理接口
 */
@RestController
@RequestMapping("/admin/skill-groups")
@RequiredArgsConstructor
public class SkillGroupController {

    private final SkillGroupService skillGroupService;
}
