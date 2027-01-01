package xyz.xuan.server.controller.blog;

import cn.dev33.satoken.annotation.SaCheckLogin;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.blog.GuestbookMessageDTO;
import xyz.xuan.pojo.vo.GuestbookMessageResultVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageVO;
import xyz.xuan.server.service.GuestbookMessageService;

/**
 * 博客留言与回复接口
 */
@RestController("blogGuestbookMessageController")
@RequestMapping("/blog/messages")
@RequiredArgsConstructor
public class GuestbookMessageController {

    private final GuestbookMessageService guestbookMessageService;

    /**
     * 查询已通过且可见的主留言和回复
     *
     * @param pageQuery 分页条件
     * @return 主留言分页结果
     */
    @GetMapping
    public ResponseResult<PageResult<GuestbookMessageVO>> getGuestbookMessagePage(@Valid PageQuery pageQuery) {
        return ResponseResult.ok(guestbookMessageService.getGuestbookMessagePage(pageQuery));
    }

    /**
     * 发表主留言
     *
     * @param guestbookMessageDTO 留言正文和私密设置
     * @return 新主留言 ID 和审核状态
     */
    @PostMapping
    @SaCheckLogin
    public ResponseResult<GuestbookMessageResultVO> addGuestbookMessage(
            @Valid @RequestBody GuestbookMessageDTO guestbookMessageDTO) {
        return ResponseResult.ok(guestbookMessageService.addGuestbookMessage(guestbookMessageDTO));
    }
}
