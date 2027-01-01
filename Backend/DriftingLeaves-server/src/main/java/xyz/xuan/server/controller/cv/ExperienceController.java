package xyz.xuan.server.controller.cv;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.cv.PublicExperienceTypeVO;
import xyz.xuan.server.service.ExperienceService;

import java.util.List;

/**
 * 简历经历接口
 */
@RestController("cvExperienceController")
@RequestMapping("/cv/experiences")
@RequiredArgsConstructor
public class ExperienceController {

    private final ExperienceService experienceService;

    /**
     * 按类型展示简历中的可见经历
     *
     * @return 包含可见经历的类型列表
     */
    @GetMapping
    public ResponseResult<List<PublicExperienceTypeVO>> getPublicExperiences() {
        return ResponseResult.ok(experienceService.getPublicExperiences());
    }
}
