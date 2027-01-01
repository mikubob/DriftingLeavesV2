package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.IpBlockDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.IpBlockVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.IpBlockService;

/**
 * IP 封禁管理接口
 */
@RestController
@RequestMapping("/admin/ip-blocks")
@RequiredArgsConstructor
public class IpBlockController {

    private final IpBlockService ipBlockService;

    /**
     * 分页查询生效中的 IP 封禁规则
     *
     * @param pageQuery 分页参数
     * @return 封禁规则分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:visitor:block:list")
    public ResponseResult<PageResult<IpBlockVO>> getIpBlockPage(@Valid PageQuery pageQuery) {
        return ResponseResult.ok(ipBlockService.getIpBlockPage(pageQuery));
    }

    /**
     * 新增或更新 IP 封禁规则
     *
     * @param ipBlockDTO 封禁地址、原因和期限
     * @return 封禁结果
     */
    @PutMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:visitor:block")
    @LogOperation(action = OperationType.BLOCK, targetType = "IP 封禁规则", targetId = "#ipBlockDTO.ip")
    public ResponseResult<Void> blockIp(@Valid @RequestBody IpBlockDTO ipBlockDTO) {
        ipBlockService.blockIp(ipBlockDTO);
        return ResponseResult.ok();
    }

    /**
     * 解除指定 IP 的封禁
     *
     * @param ip IPv4 或 IPv6 地址
     * @return 解封结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "traffic:visitor:unblock")
    @LogOperation(action = OperationType.UNBLOCK, targetType = "IP 封禁规则", targetId = "#ip")
    public ResponseResult<Void> unblockIp(@RequestParam String ip) {
        ipBlockService.unblockIp(ip);
        return ResponseResult.ok();
    }
}
