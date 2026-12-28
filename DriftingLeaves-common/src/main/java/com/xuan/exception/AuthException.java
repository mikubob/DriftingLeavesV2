package com.xuan.exception;

import lombok.Getter;

/**
 * 认证、会话及授权变更时需要客户端区分处理的异常。
 */
@Getter
public class AuthException extends RuntimeException {

    /**
     * 认证错误码，具体 HTTP 状态由服务端统一映射。
     */
    public enum Code {

        AUTH_FAILED,
        EMAIL_CODE_INVALID,
        SESSION_ACCOUNT_CHANGED,
        REAUTH_REQUIRED,
        PASSWORD_NOT_SET,
        LAST_LOGIN_METHOD,
        OAUTH_BIND_CONFLICT,
        OAUTH_NOT_BOUND,
        LAST_ADMIN,
        SERVICE_UNAVAILABLE
    }

    /**
     * 认证失败时返回给客户端的业务错误码
     */
    private final Code code;

    /**
     * 换绑时不区分验证码缺失、错误、用途不符或过期。
     *
     * @return 换绑验证码无效异常
     */
    public static AuthException invalidEmailCode() {
        return new AuthException(Code.EMAIL_CODE_INVALID, "邮箱验证码错误或已过期");
    }

    /**
     * 创建带有明确错误码的认证或授权异常。
     *
     * @param code 供客户端区分处理的错误码
     * @param message 可向客户端展示的提示
     */
    private AuthException(Code code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * 不区分账号不存在、未设密码和凭据不匹配。
     *
     * @return 统一的认证失败异常
     */
    public static AuthException failed() {
        return new AuthException(Code.AUTH_FAILED, "账号或登录凭据错误");
    }

    /**
     * 提醒页面重新读取当前账号，避免用新账号提交旧表单。
     *
     * @return 当前会话账号已变更的异常
     */
    public static AuthException accountChanged() {
        return new AuthException(Code.SESSION_ACCOUNT_CHANGED, "当前账号已变更，请刷新后重试");
    }

    /**
     * 拒绝使最后一个有效管理员失去管理能力的变更。
     *
     * @return 最后管理员保护异常
     */
    public static AuthException lastAdmin() {
        return new AuthException(Code.LAST_ADMIN, "请保留至少一个具备完整管理权限的启用管理员");
    }

    /**
     * 邮件服务未配置或暂时不能受理。
     *
     * @return 邮件服务暂不可用的异常
     */
    public static AuthException mailUnavailable() {
        return new AuthException(Code.SERVICE_UNAVAILABLE, "邮件服务暂时不可用");
    }

    /**
     * 请在最近五分钟内重新认证。
     *
     * @return 对应的认证业务异常
     */
    public static AuthException reauthRequired() {
        return new AuthException(Code.REAUTH_REQUIRED, "请在最近五分钟内重新认证");
    }

    /**
     * 当前账号尚未设置密码。
     *
     * @return 对应的认证业务异常
     */
    public static AuthException passwordNotSet() {
        return new AuthException(Code.PASSWORD_NOT_SET, "当前账号尚未设置密码");
    }

    /**
     * 请保留至少一种可用的登录方式。
     *
     * @return 对应的认证业务异常
     */
    public static AuthException lastLoginMethod() {
        return new AuthException(Code.LAST_LOGIN_METHOD, "请保留至少一种可用的登录方式");
    }

    /**
     * 该平台身份或账号已有其他绑定。
     *
     * @return 对应的认证业务异常
     */
    public static AuthException bindingConflict() {
        return new AuthException(Code.OAUTH_BIND_CONFLICT, "该平台身份或账号已有其他绑定");
    }

    /**
     * 平台身份尚未绑定。
     *
     * @return 对应的认证业务异常
     */
    public static AuthException notBound() {
        return new AuthException(Code.OAUTH_NOT_BOUND, "平台身份尚未绑定");
    }
}
