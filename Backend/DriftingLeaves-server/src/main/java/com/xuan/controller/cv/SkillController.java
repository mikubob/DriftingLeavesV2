package com.xuan.controller.cv;

import com.xuan.service.SkillService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 简历技能接口
 */
@RestController("cvSkillController")
@RequestMapping("/cv/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;
}
