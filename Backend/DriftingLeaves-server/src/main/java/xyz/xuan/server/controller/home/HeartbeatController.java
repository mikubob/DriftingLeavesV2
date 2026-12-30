package xyz.xuan.server.controller.home;

import xyz.xuan.server.service.VisitorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在线心跳接口
 */
@RestController
@RequestMapping("/heartbeat")
@RequiredArgsConstructor
public class HeartbeatController {

    private final VisitorService visitorService;
}
