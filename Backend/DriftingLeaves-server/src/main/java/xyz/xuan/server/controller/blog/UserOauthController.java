package xyz.xuan.server.controller.blog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.blog.UserOauthCallbackDTO;
import xyz.xuan.pojo.enums.OauthAction;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.pojo.vo.UserOauthAuthorizeVO;
import xyz.xuan.pojo.vo.UserOauthCallbackVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.UserOauthService;

import java.util.List;

/**
 * 第三方登录接口
 */
@RestController
@RequestMapping("/auth/oauth")
@RequiredArgsConstructor
public class UserOauthController {

    private final UserOauthService userOauthService;

    /**
     * 查询可用于博客登录的平台
     *
     * @return 已启用平台
     */
    @GetMapping("/providers")
    public ResponseResult<List<OauthSource>> getProviders() {
        return ResponseResult.ok(userOauthService.getEnabledSources());
    }

    /**
     * 获取登录或绑定的授权地址
     *
     * @param source 平台标识
     * @param action 授权用途
     * @return 平台授权地址
     */
    @GetMapping("/{source}/authorize")
    @AccessLimit(seconds = 60, maxCount = 5)
    public ResponseResult<UserOauthAuthorizeVO> authorize(@PathVariable OauthSource source,
            @RequestParam OauthAction action) {
        return ResponseResult.ok(userOauthService.authorize(source, action));
    }

    /**
     * 完成平台授权
     *
     * @param source               平台标识
     * @param userOauthCallbackDTO 授权码和状态值
     * @return 登录或绑定结果
     */
    @PostMapping("/{source}/callback")
    @AccessLimit(seconds = 60, maxCount = 5)
    public ResponseResult<UserOauthCallbackVO> completeAuthorization(@PathVariable OauthSource source,
            @Valid @RequestBody UserOauthCallbackDTO userOauthCallbackDTO) {
        return ResponseResult.ok(userOauthService.completeAuthorization(source, userOauthCallbackDTO));
    }
}
