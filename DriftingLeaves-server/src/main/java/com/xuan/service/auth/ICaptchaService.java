package com.xuan.service.auth;

import com.xuan.dto.auth.EmailCodeDTO;
import com.xuan.security.session.SessionClient;
import com.xuan.vo.auth.CaptchaVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 验证码服务接口。
 */
public interface ICaptchaService {

    /**
     * 生成当前终端使用的一次性验证码。
     *
     * @param type image 图形码或 math 数学题
     * @param client 请求终端
     * @return 验证码标识、有效秒数及图片或题目
     */
    CaptchaVO createCaptcha(String type, SessionClient client);

    /**
     * 校验发码或登录所需的图形码，无论对错都只允许校验一次。
     *
     * @param request 携带验证码标识和答案的请求
     * @param client 请求终端
     */
    void checkImageCaptcha(HttpServletRequest request, SessionClient client);

    /**
     * 按邮箱和用途发送邮件码。管理网页和手机共用后台登录用途。
     *
     * @param emailCodeDTO 邮箱和发码用途
     * @param client 请求终端
     * @param request 当前请求
     */
    void sendEmailCode(EmailCodeDTO emailCodeDTO, SessionClient client, HttpServletRequest request);

    /**
     * 原子核对并删除匹配的邮件码，避免并发登录或误删刚补发的新码。
     *
     * @param email 归一化的邮箱
     * @param code 登录邮件码
     * @param client 登录终端
     */
    void checkLoginCode(String email, String code, SessionClient client);

    /**
     * 向新邮箱发送换绑码。
     *
     * @param self 是否从个人中心换绑
     * @param operatorId 操作者 ID
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     */
    void sendChangeCode(boolean self, long operatorId, long userId, String email);

    /**
     * 原子消费指定操作者为目标账号申请的换绑码。
     *
     * @param self 是否从个人中心换绑
     * @param operatorId 操作者 ID
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     * @param code 换绑验证码
     */
    void checkChangeCode(boolean self, long operatorId, long userId, String email, String code);
}
