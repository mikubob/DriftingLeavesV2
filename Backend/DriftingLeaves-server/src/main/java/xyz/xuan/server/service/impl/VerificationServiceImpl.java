package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.captcha.LineCaptcha;
import cn.hutool.captcha.generator.RandomGenerator;
import cn.hutool.core.util.IdUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.blog.EmailCodeDTO;
import xyz.xuan.pojo.dto.blog.EmailVerificationDTO;
import xyz.xuan.pojo.vo.CaptchaVO;
import xyz.xuan.server.properties.VerificationProperties;
import xyz.xuan.server.service.VerificationService;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;

/**
 * 生成、发送和一次性核验验证码
 */
@Service
@RequiredArgsConstructor
public class VerificationServiceImpl implements VerificationService {

    private static final SecureRandom RANDOM = new SecureRandom();

    // 核验和删除原子执行，输错时扣减剩余次数，保留原过期时间
    private static final DefaultRedisScript<Long> VERIFY_EMAIL_CODE = new DefaultRedisScript<>("""
            local value = redis.call('GET', KEYS[1])
            if not value then return 0 end
            local code, remaining = string.match(value, '^(%d+):(%d+)$')
            if code == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            if tonumber(remaining) <= 1 then
                redis.call('DEL', KEYS[1])
            else
                redis.call('SET', KEYS[1], code .. ':' .. (remaining - 1), 'KEEPTTL')
            end
            return 0
            """, Long.class);

    private final VerificationProperties verificationProperties;
    private final StringRedisTemplate stringRedisTemplate;
    private final JavaMailSender mailSender;

    @Value("${app.environment}")
    private String environment;

    @Value("${spring.mail.username}")
    private String sender;

    /**
     * 生成四位图形验证码，仅在 Redis 中保存答案
     *
     * @return 验证码标识和 PNG 图片
     */
    @Override
    public CaptchaVO createCaptcha() {
        String captchaId = IdUtil.simpleUUID();
        RandomGenerator generator = new RandomGenerator("23456789ABCDEFGHJKLMNPQRSTUVWXYZ", 4);
        LineCaptcha captcha = new LineCaptcha(140, 48, generator, 12);
        String key = "dl:" + environment + ":captcha:" + captchaId;
        stringRedisTemplate.opsForValue().set(key, captcha.getCode(), verificationProperties.getCaptchaTtl());
        return new CaptchaVO(captchaId, captcha.getImageBase64Data());
    }

    /**
     * 图形验证码每次校验后作废，邮件发送成功后覆盖同用途的旧验证码
     *
     * @param emailCodeDTO 目标邮箱、用途和图形验证码
     * @throws BusinessException 图形验证码无效或邮件发送失败
     */
    @Override
    public void sendEmailCode(EmailCodeDTO emailCodeDTO) {
        String email = emailCodeDTO.getEmail();
        String purpose = emailCodeDTO.getPurpose();
        String emailKey = getEmailCodeKey(email, purpose);
        String captchaKey = "dl:" + environment + ":captcha:" + emailCodeDTO.getCaptchaId();
        String expected = stringRedisTemplate.opsForValue().getAndDelete(captchaKey);
        boolean captchaMatches = emailCodeDTO.getCaptcha().equalsIgnoreCase(expected);
        if (!captchaMatches) {
            throw new BusinessException(400, "图形验证码错误或已过期");
        }

        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String action = switch (purpose) {
            case "REGISTER" -> "注册账号";
            case "RESET_PASSWORD" -> "找回密码";
            case "BIND_EMAIL" -> "验证邮箱";
            default -> throw new BusinessException(400, "验证码用途无效");
        };
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(email);
        message.setSubject("DriftingLeaves " + action + "验证码");
        message.setText("您正在" + action + "，验证码为 " + code + "，"
                + verificationProperties.getEmailCodeTtl().toSeconds() + " 秒内有效。请勿向他人透露验证码。");
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            throw new BusinessException(500, "验证码邮件发送失败");
        }
        stringRedisTemplate.opsForValue().set(emailKey, code + ":5", verificationProperties.getEmailCodeTtl());
    }

    /**
     * 核验当前用途的六位邮箱验证码
     *
     * @param verification 邮箱及验证码
     * @param purpose      接口指定的用途
     * @throws BusinessException 验证码无效
     */
    @Override
    public void verifyEmailCode(EmailVerificationDTO verification, String purpose) {
        String key = getEmailCodeKey(verification.getEmail(), purpose);
        Long consumed = stringRedisTemplate.execute(VERIFY_EMAIL_CODE, List.of(key), verification.getEmailCode());
        boolean verified = Long.valueOf(1).equals(consumed);
        if (!verified) {
            throw new BusinessException(400, "邮箱验证码错误或已过期");
        }
    }

    /**
     * 按环境、用途和邮箱隔离验证码，换绑时还须匹配当前博客账号
     *
     * @param email   目标邮箱
     * @param purpose 验证码用途
     * @return Redis 键
     */
    private String getEmailCodeKey(String email, String purpose) {
        String prefix = "dl:" + environment + ":email-code:" + purpose + ":";
        if ("BIND_EMAIL".equals(purpose)) {
            Long userId = StpUtil.getLoginIdAsLong();
            prefix += userId + ":";
        }
        return prefix + email.toLowerCase(Locale.ROOT);
    }
}
