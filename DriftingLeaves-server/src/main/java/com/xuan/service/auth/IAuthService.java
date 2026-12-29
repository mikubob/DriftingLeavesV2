package com.xuan.service.auth;

import com.xuan.dto.LoginDTO;
import com.xuan.enumeration.SessionClient;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.auth.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * 登录认证、会话签发与设备管理。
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

    /**
     * 签发当前终端的会话，网页和手机分别传递凭据。
     *
     * @param userId 已通过凭据校验的用户 ID
     * @param client 登录终端
     * @param bindingId 本次认证使用的绑定 ID，密码或邮箱登录时为空
     * @param request 当前请求
     * @param response 当前响应
     * @return 登录结果
     */
    SessionVO createSession(long userId, SessionClient client, Long bindingId,
                            HttpServletRequest request, HttpServletResponse response);

    /**
     * 退出当前终端，不影响同一账号的其他会话。
     *
     * @param response 用于清除本站 Cookie 的响应
     */
    void logout(HttpServletResponse response);

    /**
     * 查看目标账号的有效手机会话，不返回网页会话和登录令牌。
     *
     * @param userId 目标账号 ID
     * @return 按登录时间倒序排列的摘要，没有有效手机会话时返回空列表
     */
    List<MobileSessionVO> listMobileSessions(Long userId);

    /**
     * 只撤销目标账号下与摘要匹配的手机会话，已失效或不属于该账号时返回 404。
     *
     * @param userId 目标账号 ID
     * @param sessionId 手机会话列表返回的摘要
     */
    void revokeMobileSession(Long userId, String sessionId);

    /**
     * 撤销目标账号在管理网页、博客网页和 Android 上的全部会话，允许操作本人。
     *
     * @param userId 目标账号 ID
     */
    void revokeAllSessions(Long userId);
}
