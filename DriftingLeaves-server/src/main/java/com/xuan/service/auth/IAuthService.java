package com.xuan.service.auth;

import com.xuan.dto.auth.LoginDTO;
import com.xuan.security.session.SessionClient;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 登录认证服务接口。
 */
public interface IAuthService {

    /**
     * 校验登录凭据并创建当前终端的会话。
     *
     * @param loginDTO 登录参数
     * @param client 登录终端
     * @param request 当前请求
     * @param response 用于写入网页会话的响应
     * @return 登录结果
     */
    SessionVO login(LoginDTO loginDTO, SessionClient client, HttpServletRequest request, HttpServletResponse response);
}
