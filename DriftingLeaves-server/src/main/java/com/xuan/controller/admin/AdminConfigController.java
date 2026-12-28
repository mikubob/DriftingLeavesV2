package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.site.ConfigDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.IConfigService;
import com.xuan.vo.site.ConfigVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端站点配置接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/configs")
@RequiredArgsConstructor
public class AdminConfigController {

    private final IConfigService configService;

    /**
     * 查询站点及互动配置。
     *
     * @param configKey 指定配置键，不传时查询全部三种配置
     * @return 匹配的配置列表
     */
    @GetMapping
    @SaCheckPermission("blog:config:query")
    public Result<List<ConfigVO>> list(@RequestParam(required = false) String configKey) {
        return Result.ok(configService.list(configKey));
    }

    /**
     * 保存指定配置，不改变已有审核结果。
     *
     * @param configKey 要保存的配置键
     * @param form 内容、说明和公开标记
     * @return 保存后的配置
     */
    @PutMapping("/{configKey}")
    @SaCheckPermission("blog:config:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:config", targetId = "#configKey",
            fields = {"isPublic"})
    public Result<ConfigVO> update(
            @PathVariable @Pattern(regexp = "site|comment|message") String configKey,
            @Valid @RequestBody ConfigDTO form) {
        ConfigVO result = configService.update(configKey, form);
        log.info("保存配置成功，配置键={}", configKey);
        return Result.ok(result);
    }
}
