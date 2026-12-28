package com.xuan.controller.me;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.xuan.annotation.OperationLog;
import com.xuan.annotation.RateLimit;
import com.xuan.dto.EmailDTO;
import com.xuan.dto.auth.PasswordClearDTO;
import com.xuan.dto.auth.PasswordSetDTO;
import com.xuan.dto.auth.ProfilePatchDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.IOAuthService;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 本人账号接口。
 */
@Slf4j
@SaCheckLogin
@RestController
@RequestMapping("/me")
@RequiredArgsConstructor
public class MeController {

    private final IAccountService accountService;
    private final IOAuthService oAuthService;

    /**
     * 恢复当前账号资料和授权。
     *
     * @return 当前账号的角色、权限、数据范围及菜单
     */
    @GetMapping
    public Result<AccountVO> getCurrentAccount() {
        AccountVO account = accountService.getCurrentAccount();
        log.debug("查询当前账号，用户 ID={}", account.getUser().getUserId());
        return Result.ok(account);
    }

    /**
     * 更新本人资料和邮箱。
     *
     * @param profilePatchDTO 本次提交的资料
     * @return 保存后的本人资料
     */
    @PatchMapping
    @OperationLog(value = OperationType.UPDATE, target = "me:profile", targetId = "#operatorId")
    public Result<UserVO> updateProfile(@Valid @RequestBody ProfilePatchDTO profilePatchDTO) {
        UserVO user = accountService.updateProfile(profilePatchDTO);
        log.info("更新本人资料成功，用户 ID={}", user.getUserId());
        return Result.ok(user);
    }

    /**
     * 给本人待换绑的邮箱发码。
     *
     * @param emailDTO 新邮箱
     * @return 操作结果
     */
    @PostMapping("/email-change-code")
    @RateLimit(tokens = 6, burstCapacity = 6, timeWindow = 60)
    @OperationLog(value = OperationType.EMAIL_CODE, target = "me:profile", targetId = "#operatorId")
    public Result<Void> sendProfileEmailCode(@Valid @RequestBody EmailDTO emailDTO) {
        accountService.sendProfileEmailCode(emailDTO.getEmail());
        log.info("发送本人换绑验证码成功");
        return Result.ok(null);
    }

    /**
     * 首次设置或修改本人密码。
     *
     * @param passwordSetDTO 密码参数
     * @return 操作结果
     */
    @PutMapping("/password")
    @RateLimit(tokens = 10, burstCapacity = 10, timeWindow = 60)
    @OperationLog(value = OperationType.UPDATE, target = "me:password", targetId = "#operatorId")
    public Result<Void> setPassword(@Valid @RequestBody PasswordSetDTO passwordSetDTO) {
        accountService.setPassword(passwordSetDTO);
        log.info("设置本人密码成功");
        return Result.ok(null);
    }

    /**
     * 验证原密码并清除本人密码。
     *
     * @param passwordClearDTO 原密码请求体
     * @return 操作结果
     */
    @DeleteMapping("/password")
    @RateLimit(tokens = 10, burstCapacity = 10, timeWindow = 60)
    @OperationLog(value = OperationType.DELETE, target = "me:password", targetId = "#operatorId")
    public Result<Void> clearPassword(@Valid @RequestBody PasswordClearDTO passwordClearDTO) {
        accountService.clearPassword(passwordClearDTO.getCurrentPassword());
        log.info("清除本人密码成功");
        return Result.ok(null);
    }

    /**
     * 查询本人已绑定的平台。
     *
     * @return 绑定摘要列表
     */
    @GetMapping("/oauth-bindings")
    public Result<List<BindingVO>> listBindings() {
        List<BindingVO> bindings = oAuthService.listBindings();
        log.debug("查询本人绑定，数量={}", bindings.size());
        return Result.ok(bindings);
    }

    /**
     * 解除本人指定平台的绑定。
     *
     * @param source 平台编码
     * @return 操作结果
     */
    @DeleteMapping("/oauth-bindings/{source}")
    @OperationLog(value = OperationType.DELETE, target = "me:oauth", targetId = "#operatorId")
    public Result<Void> unbindPlatform(@PathVariable String source) {
        oAuthService.unbindPlatform(source);
        log.info("解除本人平台绑定成功，平台={}", source);
        return Result.ok(null);
    }
}
