package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.annotation.SaCheckLogin;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.blog.FriendLinkApplyDTO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkGroupVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.service.FriendLinkService;

import java.util.List;

/**
 * 博客友链展示和申请接口
 */
@RestController("blogFriendLinkController")
@RequestMapping("/blog/links")
@RequiredArgsConstructor
public class FriendLinkController {

    private final FriendLinkService friendLinkService;

    /**
     * 按分组查询已通过且可见的友链
     *
     * @return 有公开友链的分组
     */
    @GetMapping
    public ResponseResult<List<PublicFriendLinkGroupVO>> getPublicFriendLinks() {
        return ResponseResult.ok(friendLinkService.getPublicFriendLinks());
    }

    /**
     * 提交友链申请
     *
     * @param friendLinkApplyDTO 网站资料
     * @return 待审友链 ID
     */
    @PostMapping
    @SaCheckLogin
    @AccessLimit(seconds = 60, maxCount = 10)
    public ResponseResult<Long> applyFriendLink(@Valid @RequestBody FriendLinkApplyDTO friendLinkApplyDTO) {
        return ResponseResult.ok(friendLinkService.applyFriendLink(friendLinkApplyDTO));
    }
}
