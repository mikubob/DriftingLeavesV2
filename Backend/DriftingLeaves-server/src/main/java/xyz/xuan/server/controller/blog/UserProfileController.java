package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.blog.EmailVerificationDTO;
import xyz.xuan.pojo.dto.blog.UserPasswordDTO;
import xyz.xuan.pojo.dto.blog.UserProfileDTO;
import xyz.xuan.pojo.enums.OauthSource;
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

    /**
     * 修改本人昵称和简介
     *
     * @param userProfileDTO 公开资料
     * @return 修改结果
     */
    @PutMapping
    public ResponseResult<Void> updateCurrentUserProfile(@Valid @RequestBody UserProfileDTO userProfileDTO) {
        userService.updateCurrentUserProfile(userProfileDTO);
        return ResponseResult.ok();
    }

    /**
     * 验证、绑定或换绑本人邮箱
     *
     * @param emailVerificationDTO 目标邮箱和验证码
     * @return 验证结果
     */
    @PutMapping("/email")
    public ResponseResult<Void> updateCurrentUserEmail(@Valid @RequestBody EmailVerificationDTO emailVerificationDTO) {
        userService.updateCurrentUserEmail(emailVerificationDTO);
        return ResponseResult.ok();
    }

    /**
     * 设置或修改本站密码
     *
     * @param userPasswordDTO 本站新密码
     * @return 设置结果
     */
    @PutMapping("/password")
    public ResponseResult<Void> updateCurrentUserPassword(@Valid @RequestBody UserPasswordDTO userPasswordDTO) {
        userService.updateCurrentUserPassword(userPasswordDTO.getNewPassword());
        return ResponseResult.ok();
    }

    /**
     * 清除本人本站密码
     *
     * @return 清除结果
     */
    @DeleteMapping("/password")
    public ResponseResult<Void> clearCurrentUserPassword() {
        userService.clearCurrentUserPassword();
        return ResponseResult.ok();
    }

    /**
     * 解绑本人指定平台
     *
     * @param source 平台标识
     * @return 解绑结果
     */
    @DeleteMapping("/oauth/{source}")
    public ResponseResult<Void> unbindUserOauth(@PathVariable OauthSource source) {
        userService.unbindUserOauth(source);
        return ResponseResult.ok();
    }
}
