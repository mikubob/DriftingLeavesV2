package xyz.xuan.server.controller.admin;

import xyz.xuan.server.service.IpBlockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * IP 封禁管理接口
 */
@RestController
@RequestMapping("/admin/ip-blocks")
@RequiredArgsConstructor
public class IpBlockController {

    private final IpBlockService ipBlockService;
}
