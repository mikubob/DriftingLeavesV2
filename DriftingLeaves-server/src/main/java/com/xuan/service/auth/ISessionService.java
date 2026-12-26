package com.xuan.service.auth;

import com.xuan.security.session.SessionClient;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 登录会话服务接口。
 */
public interface ISessionService {

    /**
     * 签发当前终端的会话，网页和手机分别传递凭据。
     *
     * @param userId 已通过凭据校验的用户 ID
     * @param client 登录终端
     * @param request 当前请求
     * @param response 当前响应
     * @return 登录结果
     */
    SessionVO login(long userId, SessionClient client, HttpServletRequest request, HttpServletResponse response);

    /**
     * 退出当前终端，不影响同一账号的其他会话。
     *
     * @param response 用于清除本站 Cookie 的响应
     */
    void logout(HttpServletResponse response);
}
