package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.annotation.RateLimit;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.EmailDTO;
import com.xuan.dto.system.UserCreateDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.dto.system.UserQueryDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.auth.ISessionService;
import com.xuan.service.system.IUserService;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.system.UserRowVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.UniqueElements;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端账号资料、换绑邮箱、分配角色、批量启停、删除与设备会话接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final IUserService userService;
    private final IAccountService accountService;
    private final ISessionService sessionService;

    /**
     * 分页查询账号及已分配的角色
     *
     * @param queryDTO 账号筛选和分页参数
     * @return 账号分页结果
     */
    @GetMapping
    @SaCheckPermission("sys:user:query")
    public Result<Page<UserRowVO>> pageUsers(@Valid @ModelAttribute UserQueryDTO queryDTO) {
        log.debug("分页查询后台账号，页码={}，每页条数={}", queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(userService.pageUsers(queryDTO));
    }

    /**
     * 新增账号，指定角色时同时检查分配权限
     *
     * @param createDTO 新增账号参数
     * @return 新增的账号
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("sys:user:create")
    @OperationLog(value = OperationType.CREATE, target = "sys:user", targetId = "#result.data.userId",
            fields = {"status", "roleIds"})
    public Result<UserRowVO> addUser(@Valid @RequestBody UserCreateDTO createDTO) {
        UserRowVO user = userService.addUser(createDTO);
        log.info("新增账号成功，用户 ID={}", user.getUserId());
        return Result.ok(user);
    }

    /**
     * 修改账号资料、状态或角色，按提交的字段分别检查权限
     *
     * @param userId 目标账号 ID
     * @param patchDTO 本次提交的资料和角色
     * @return 修改后的账号
     */
    @PatchMapping("/{userId}")
    @SaCheckPermission(value = {"sys:user:update", "sys:user:assignRole"}, mode = SaMode.OR)
    @OperationLog(value = OperationType.UPDATE, target = "sys:user", targetId = "#userId",
            fields = {"status", "roleIds"})
    public Result<UserRowVO> updateUser(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String userId,
            @Valid @RequestBody UserPatchDTO patchDTO) {
        UserRowVO user = userService.updateUser(Long.valueOf(userId), patchDTO);
        log.info("修改账号成功，用户 ID={}", userId);
        return Result.ok(user);
    }

    /**
     * 向目标账号的新邮箱发送后台换绑码
     *
     * @param userId 目标账号 ID
     * @param emailDTO 待验证的新邮箱
     * @return 操作结果
     */
    @PostMapping("/{userId}/email-change-code")
    @SaCheckPermission("sys:user:update")
    @RateLimit(tokens = 6, burstCapacity = 6, timeWindow = 60)
    @OperationLog(value = OperationType.EMAIL_CODE, target = "sys:user", targetId = "#userId")
    public Result<Void> sendEmailChangeCode(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String userId,
            @Valid @RequestBody EmailDTO emailDTO) {
        accountService.adminEmailCode(Long.parseLong(userId), emailDTO.getEmail());
        log.info("发送后台换绑验证码成功，用户 ID={}", userId);
        return Result.ok(null);
    }

    /**
     * 批量启停账号
     *
     * @param statusDTO 账号 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("sys:user:update")
    @OperationLog(value = OperationType.STATUS, target = "sys:user", targetId = "#statusDTO.ids",
            fields = {"status"})
    public Result<Void> batchUpdateStatus(@Valid @RequestBody BinaryStatusDTO statusDTO) {
        userService.batchUpdateStatus(statusDTO.getIds(), statusDTO.getStatus());
        log.info("批量修改账号状态成功，数量={}，状态={}", statusDTO.getIds().size(), statusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 删除一个或多个账号
     *
     * @param ids 以逗号分隔的账号 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:user:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:user", targetId = "#ids")
    public Result<Void> batchDeleteUsers(
            @RequestParam @Size(min = 1, max = 100) @UniqueElements
            List<@Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String> ids) {
        userService.batchDeleteUsers(ids.stream().map(Long::valueOf).toList());
        log.info("删除账号成功，数量={}", ids.size());
        return Result.ok(null);
    }

    /**
     * 查看目标账号的有效手机会话
     *
     * @param userId 目标账号 ID
     * @return 手机会话摘要列表，没有有效会话时返回空数组
     */
    @GetMapping("/{userId}/mobile-sessions")
    @SaCheckPermission("sys:user:update")
    public Result<List<MobileSessionVO>> listMobileSessions(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String userId) {
        log.debug("查询手机会话，用户 ID={}", userId);
        return Result.ok(sessionService.mobileSessions(Long.valueOf(userId)));
    }

    /**
     * 撤销目标账号的一次手机登录
     *
     * @param userId 目标账号 ID
     * @param sessionId 手机会话列表返回的摘要
     * @return 操作结果
     */
    @DeleteMapping("/{userId}/mobile-sessions/{sessionId}")
    @SaCheckPermission("sys:user:update")
    @OperationLog(value = OperationType.REVOKE_MOBILE, target = "sys:user", targetId = "#userId")
    public Result<Void> revokeMobile(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String userId,
            @PathVariable @Pattern(regexp = "[a-f0-9]{64}") String sessionId) {
        sessionService.revokeMobile(Long.valueOf(userId), sessionId);
        log.info("撤销手机会话成功，用户 ID={}", userId);
        return Result.ok(null);
    }

    /**
     * 撤销目标账号的全部网页和手机会话
     *
     * @param userId 目标账号 ID
     * @return 操作结果
     */
    @DeleteMapping("/{userId}/sessions")
    @SaCheckPermission("sys:user:update")
    @OperationLog(value = OperationType.REVOKE_ALL, target = "sys:user", targetId = "#userId")
    public Result<Void> revokeAll(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String userId) {
        sessionService.revokeAll(Long.valueOf(userId));
        log.info("撤销账号全部会话成功，用户 ID={}", userId);
        return Result.ok(null);
    }
}
