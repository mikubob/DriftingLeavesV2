package xyz.xuan.server.controller.cv;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.cv.PublicSkillGroupVO;
import xyz.xuan.server.service.SkillService;

import java.util.List;

/**
 * 简历技能接口
 */
@RestController("cvSkillController")
@RequestMapping("/cv/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;

    /**
     * 按分组展示简历中的可见技能
     *
     * @return 包含可见技能的分组列表
     */
    @GetMapping
    public ResponseResult<List<PublicSkillGroupVO>> getPublicSkills() {
        return ResponseResult.ok(skillService.getPublicSkills());
    }
}
