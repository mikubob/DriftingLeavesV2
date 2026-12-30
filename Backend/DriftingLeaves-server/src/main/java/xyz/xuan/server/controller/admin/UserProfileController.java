package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.server.service.UserService;

/**
 * 后台当前账号与权限接口
 */
@RestController("adminUserProfileController")
@RequestMapping("/admin/me")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserService userService;

    /**
     * 查询当前登录的后台用户信息
     *
     * @return 用户资料、已绑定平台、角色和权限
     */
    @GetMapping
    public ResponseResult<UserProfileVO> getCurrentUserProfile() {
        UserProfileVO userProfile = userService.getCurrentUserProfile(SaManager.getStpLogic("admin"));
        return ResponseResult.ok(userProfile);
    }
}
