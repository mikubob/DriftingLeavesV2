package com.xuan.controller.auth;

import com.xuan.annotation.RateLimit;
import com.xuan.dto.auth.OAuthAuthorizeDTO;
import com.xuan.dto.auth.OAuthCallbackDTO;
import com.xuan.dto.auth.TicketDTO;
import com.xuan.result.Result;
import com.xuan.service.auth.IOAuthService;
import com.xuan.vo.auth.OAuthAuthorizeVO;
import com.xuan.vo.auth.OAuthExchangeVO;
import com.xuan.vo.auth.ProviderVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * 网页第三方登录、绑定与回调接口。
 */
@Slf4j
@RestController
@RequestMapping("/auth/oauth")
@RequiredArgsConstructor
public class OAuthController {

    private final IOAuthService oAuthService;

    /**
     * 查询当前可用平台。
     *
     * @param request 网页请求
     * @return 启用的平台列表
     */
    @GetMapping("/providers")
    public Result<List<ProviderVO>> listProviders(HttpServletRequest request) {
        List<ProviderVO> providers = oAuthService.listProviders(request);
        log.debug("查询可用平台，数量={}", providers.size());
        return Result.ok(providers);
    }

    /**
     * 发起网页授权。
     *
     * @param source 平台编码
     * @param authorizeDTO 本次操作
     * @param request 发起站点请求
     * @param response 浏览器响应
     * @return 授权地址和有效秒数
     */
    @PostMapping("/{source}/authorize")
    @RateLimit(tokens = 15, burstCapacity = 15, timeWindow = 60)
    public Result<OAuthAuthorizeVO> authorize(@PathVariable String source,
                                              @Valid @RequestBody OAuthAuthorizeDTO authorizeDTO,
                                              HttpServletRequest request, HttpServletResponse response) {
        OAuthAuthorizeVO result = oAuthService.authorize(source, authorizeDTO.getOperation(), request, response);
        log.info("发起网页授权成功，平台={}，操作={}", source, authorizeDTO.getOperation());
        return Result.ok(result);
    }

    /**
     * 处理平台回调，不向完成页传递来源地址。
     *
     * @param source 平台编码
     * @param parameters 回调查询参数
     * @param request 浏览器导航请求
     * @return 跳转到发起站点完成页的响应
     */
    @GetMapping("/{source}/callback")
    public ResponseEntity<Void> callback(@PathVariable String source,
                                         @RequestParam MultiValueMap<String, String> parameters,
                                         HttpServletRequest request) {
        URI location = oAuthService.callback(source, OAuthCallbackDTO.parse(parameters), request);
        log.debug("处理网页授权回调，平台={}", source);
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header("Referrer-Policy", "no-referrer")
                .location(location)
                .build();
    }

    /**
     * 在原站点兑换授权结果。
     *
     * @param ticketDTO 一次性票据
     * @param request 完成页请求
     * @param response 登录成功时写入 Cookie 的响应
     * @return 登录会话或绑定摘要
     */
    @PostMapping("/exchange")
    public Result<OAuthExchangeVO> exchange(@Valid @RequestBody TicketDTO ticketDTO,
                                            HttpServletRequest request, HttpServletResponse response) {
        OAuthExchangeVO result = oAuthService.exchange(ticketDTO.getTicket(), request, response);
        log.info("兑换网页授权成功，操作={}", result.getOperation());
        return Result.ok(result);
    }
}
