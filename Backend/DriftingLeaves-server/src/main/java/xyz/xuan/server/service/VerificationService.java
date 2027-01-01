package xyz.xuan.server.service;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.blog.EmailCodeDTO;
import xyz.xuan.pojo.dto.blog.EmailVerificationDTO;
import xyz.xuan.pojo.enums.EmailCodePurpose;
import xyz.xuan.pojo.vo.CaptchaVO;

/**
 * 博客图形和邮箱验证码服务
 */
public interface VerificationService {

    /**
     * 生成一次性图形验证码
     *
     * @return 验证码标识和图片
     */
    CaptchaVO createCaptcha();

    /**
     * 校验图形验证码并发送邮件
     *
     * @param emailCodeDTO 目标邮箱、用途及图形验证码
     * @throws BusinessException 图形验证码无效或发送失败
     */
    void sendEmailCode(EmailCodeDTO emailCodeDTO);

    /**
     * 按业务用途核验并消费邮箱验证码
     *
     * @param verification 邮箱和验证码
     * @param purpose      当前操作要求的用途
     * @throws BusinessException 验证码错误、过期或已使用
     */
    void verifyEmailCode(EmailVerificationDTO verification, EmailCodePurpose purpose);
}
