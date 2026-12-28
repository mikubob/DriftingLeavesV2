package com.xuan.controller.analytics;

import com.xuan.annotation.RateLimit;
import com.xuan.dto.stats.OnlineTicketDTO;
import com.xuan.result.Result;
import com.xuan.service.stats.IOnlineService;
import com.xuan.vo.stats.OnlineTicketVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * 三站在线票据接口。
 */
@Slf4j
@RestController
@RequestMapping("/analytics")
@RequiredArgsConstructor
public class OnlineController {

    private final IOnlineService onlineService;

    /**
     * 签发一次性在线票据。
     *
     * @param onlineTicketDTO 在线票据申请参数
     * @param request 当前请求
     * @return 票据和有效秒数
     */
    @PostMapping("/online-tickets")
    @RateLimit(tokens = 120, burstCapacity = 120, timeUnit = TimeUnit.MINUTES)
    public Result<OnlineTicketVO> issueOnlineTicket(
            @Valid @RequestBody OnlineTicketDTO onlineTicketDTO,
            HttpServletRequest request) {
        log.debug("签发一次性在线票据，站点={}", onlineTicketDTO.getSiteCode());
        return Result.ok(onlineService.issueOnlineTicket(onlineTicketDTO, request));
    }
}
