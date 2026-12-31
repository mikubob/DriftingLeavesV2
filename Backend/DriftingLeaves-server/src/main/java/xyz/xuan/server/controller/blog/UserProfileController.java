package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.UserService;

/**
 * 博客当前账号与权限接口
 */
@RestController("blogUserProfileController")
@RequestMapping("/me")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserService userService;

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

    /**
     * 上传并更换当前登录用户的头像
     *
     * @param file 头像图片
     * @return 新头像签名地址
     */
    @PostMapping("/avatar")
    @AccessLimit(seconds = 60, maxCount = 3)
    public ResponseResult<UserAvatarVO> updateCurrentUserAvatar(@RequestParam("file") MultipartFile file) {
        return ResponseResult.ok(userService.updateCurrentUserAvatar(file));
    }
}
