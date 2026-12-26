package com.xuan.service.auth.impl;

import cn.hutool.captcha.LineCaptcha;
import cn.hutool.captcha.generator.RandomGenerator;
import cn.hutool.crypto.digest.DigestUtil;
import com.xuan.dto.auth.EmailCodeDTO;
import com.xuan.exception.AuthException;
import com.xuan.integration.mail.MailSender;
import com.xuan.security.session.SessionClient;
import com.xuan.service.auth.ICaptchaService;
import com.xuan.service.system.IRateLimitService;
import com.xuan.vo.auth.CaptchaVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 验证码服务实现类。
 */
@Service
@RequiredArgsConstructor
public class CaptchaServiceImpl implements ICaptchaService {

    private static final String CAPTCHA = "drifting-leaves:captcha:";
    private static final String EMAIL = "drifting-leaves:email-code:";
    private static final int CAPTCHA_SECONDS = 120;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final RedisScript<Long> USE_CODE =
            RedisScript.of(new ClassPathResource("lua/consume-code.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final IRateLimitService rateLimitService;
    private final MailSender mailSender;

    /**
     * 生成当前终端使用的一次性验证码。
     *
     * @param type image 图形码或 math 数学题
     * @param client 请求终端
     * @return 验证码标识、有效秒数及图片或题目
     */
    @Override
    public CaptchaVO captcha(String type, SessionClient client) {
        String id = UUID.randomUUID().toString();
        CaptchaVO.CaptchaVOBuilder result = CaptchaVO.builder().captchaId(id).expiresIn(CAPTCHA_SECONDS);
        String answer;
        if ("image".equals(type)) {
            LineCaptcha image = new LineCaptcha(180, 60, new RandomGenerator("0123456789", 6), 20);
            answer = image.getCode();
            result.imageBase64(image.getImageBase64());
        } else if ("math".equals(type)) {
            int left = RANDOM.nextInt(1, 50);
            int right = RANDOM.nextInt(1, 50);
            answer = Integer.toString(left + right);
            result.question(left + " + " + right + " = ?");
        } else {
            throw new IllegalArgumentException("验证码类型不合法");
        }
        redis.opsForValue().set(CAPTCHA + id, client.getDevice() + ":" + type + ":" + answer,
                Duration.ofSeconds(CAPTCHA_SECONDS));
        return result.build();
    }

    /**
     * 校验发码或登录所需的图形码，无论对错都只允许校验一次。
     *
     * @param request 携带验证码标识和答案的请求
     * @param client 请求终端
     */
    @Override
    public void checkImage(HttpServletRequest request, SessionClient client) {
        String id = request.getHeader("X-Captcha-Id");
        String code = request.getHeader("X-Captcha-Code");
        if (id == null || !id.matches("[0-9a-f-]{36}")) {
            throw new IllegalArgumentException("图形验证码标识不合法");
        }
        String saved = redis.opsForValue().getAndDelete(CAPTCHA + id);
        if (code == null || !code.matches("[0-9]{6}") || !(client.getDevice() + ":image:" + code).equals(saved)) {
            throw new IllegalArgumentException("图形验证码错误或已过期");
        }
    }

    /**
     * 按邮箱和用途发送邮件码。管理网页和手机共用后台登录用途。
     *
     * @param dto 邮箱和发码用途
     * @param client 请求终端
     * @param request 当前请求
     */
    @Override
    public void sendCode(EmailCodeDTO dto, SessionClient client, HttpServletRequest request) {
        // 1. 先消费图形码，再按归一化邮箱限制跨 IP 的发送频率。
        checkImage(request, client);
        boolean register = "REGISTER".equals(dto.getPurpose());
        if (register && client != SessionClient.BLOG) {
            throw new IllegalArgumentException("仅博客支持注册");
        }
        String mailbox = DigestUtil.sha256Hex(dto.getEmail());
        rateLimitService.consumePerMinute("auth:send:" + mailbox, 3);

        // 2. 邮件服务受理后才替换同一用途的旧码，投递失败不产生可用的新码。
        String purpose = register ? "REGISTER" : loginPurpose(client);
        String title = register ? "博客注册" : client == SessionClient.BLOG ? "博客登录" : "后台登录";
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        mailSender.send(dto.getEmail(), title + "验证码", "您的" + title + "验证码为 " + code + "，5 分钟内有效，请勿转发。");
        redis.opsForValue().set(EMAIL + purpose + ":" + mailbox, code, Duration.ofMinutes(5));
    }

    /**
     * 原子核对并删除匹配的邮件码，避免并发登录或误删刚补发的新码。
     *
     * @param email 归一化的邮箱
     * @param code 登录邮件码
     * @param client 登录终端
     */
    @Override
    public void checkLoginCode(String email, String code, SessionClient client) {
        String mailbox = DigestUtil.sha256Hex(email);
        rateLimitService.consumePerMinute("auth:verify:" + mailbox, 10);
        String key = EMAIL + loginPurpose(client) + ":" + mailbox;
        if (!Long.valueOf(1).equals(redis.execute(USE_CODE, List.of(key), code))) {
            throw AuthException.failed();
        }
    }

    /**
     * 两个后台终端共用邮件码，博客登录单独校验。
     *
     * @param client 申请或使用验证码的登录终端
     * @return 区分博客与后台的登录验证码用途
     */
    private String loginPurpose(SessionClient client) {
        return client == SessionClient.BLOG ? "BLOG_LOGIN" : "ADMIN_LOGIN";
    }
}
