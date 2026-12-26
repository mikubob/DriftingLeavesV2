package com.xuan.controller.me;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.xuan.result.Result;
import com.xuan.service.auth.IAccountService;
import com.xuan.vo.auth.AccountVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 本人账号接口。
 */
@Slf4j
@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class MeController {

    private final IAccountService accountService;

    /**
     * 恢复当前账号资料和授权。
     *
     * @return 当前账号的角色、权限、数据范围及菜单
     */
    @GetMapping
    @SaCheckLogin
    public Result<AccountVO> current() {
        AccountVO account = accountService.current();
        log.debug("查询当前账号，用户 ID={}", account.getUser().getUserId());
        return Result.ok(account);
    }
}
