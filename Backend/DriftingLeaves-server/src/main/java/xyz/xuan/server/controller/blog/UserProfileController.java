package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.UserOauthService;
import xyz.xuan.server.service.UserService;

/**
 * 博客当前账号与权限接口
 */
@RestController("blogUserProfileController")
@RequestMapping("/me")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserService userService;
    private final UserOauthService userOauthService;
    private final FileRecordService fileRecordService;

    /**
     * 查询当前登录的博客用户信息
     *
     * @return 用户资料、已绑定平台、角色和权限
     */
    @GetMapping
    public ResponseResult<UserProfileVO> getCurrentUserProfile() {
        UserProfileVO userProfile = userService.getCurrentUserProfile(StpUtil.getStpLogic());
        return ResponseResult.ok(userProfile);
    }
}
