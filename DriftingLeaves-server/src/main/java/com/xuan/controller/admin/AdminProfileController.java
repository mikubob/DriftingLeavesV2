package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.site.OwnerProfileDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.IOwnerProfileService;
import com.xuan.vo.site.AdminProfileVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端站长名片接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/profile")
@RequiredArgsConstructor
public class AdminProfileController {

    private final IOwnerProfileService ownerProfileService;

    /**
     * 读取站长名片。
     *
     * @return 公开资料和维护时间，未设置时为 null
     */
    @GetMapping
    @SaCheckPermission("site:ownerProfile:query")
    public Result<AdminProfileVO> detail() {
        return Result.ok(ownerProfileService.detail());
    }

    /**
     * 保存站长名片，公开邮箱与登录账号独立。
     *
     * @param form 三站共用的名片资料
     * @return 保存后的名片
     */
    @PutMapping
    @SaCheckPermission("site:ownerProfile:update")
    @OperationLog(value = OperationType.UPDATE, target = "site:ownerProfile", targetId = "1")
    public Result<AdminProfileVO> save(@Valid @RequestBody OwnerProfileDTO form) {
        AdminProfileVO result = ownerProfileService.save(form);
        log.info("保存站长名片成功");
        return Result.ok(result);
    }
}
