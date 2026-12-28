package com.xuan.service.auth;

import com.xuan.dto.auth.OAuthCallbackDTO;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.OAuthAuthorizeVO;
import com.xuan.vo.auth.OAuthExchangeVO;
import com.xuan.vo.auth.ProviderVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.net.URI;
import java.util.List;

/**
 * 网页第三方登录和三端本人绑定管理接口。
 */
public interface IOAuthService {

    /**
     * 仅列出已启用的网页平台。
     *
     * @param request 待核对来源的请求
     * @return 平台编码与显示名
     */
    List<ProviderVO> listProviders(HttpServletRequest request);

    /**
     * 发起登录或绑定，绑定须验证当前会话和近期身份。
     *
     * @param source 平台编码
     * @param operation 登录或绑定
     * @param request 发起网页的请求
     * @param response 写入浏览器凭据的响应
     * @return 授权地址及有效秒数
     */
    OAuthAuthorizeVO authorize(String source, String operation, HttpServletRequest request,
                               HttpServletResponse response);

    /**
     * 验证回调后只允许返回发起站点的完成页。
     *
     * @param source 回调平台
     * @param callbackDTO 回调参数
     * @param request 携带浏览器凭据的请求
     * @return 固定完成页及结果片段
     */
    URI callback(String source, OAuthCallbackDTO callbackDTO, HttpServletRequest request);

    /**
     * 在原浏览器和站点兑换一次，绑定还须使用原会话。
     *
     * @param ticket 一次性票据
     * @param request 完成页发起的请求
     * @param response 登录时写入会话的响应
     * @return 会话或绑定摘要
     */
    OAuthExchangeVO exchange(String ticket, HttpServletRequest request, HttpServletResponse response);

    /**
     * 三端均可查询本人绑定。
     *
     * @return 绑定摘要列表
     */
    List<BindingVO> listBindings();

    /**
     * 近期认证后解除本人绑定，保留至少一种登录方式。
     *
     * @param source 平台编码
     */
    void unbindPlatform(String source);
}
