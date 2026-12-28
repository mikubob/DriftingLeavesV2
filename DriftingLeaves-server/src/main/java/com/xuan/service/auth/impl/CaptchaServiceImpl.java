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

    private final StringRedisTemplate stringRedisTemplate;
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
    public CaptchaVO createCaptcha(String type, SessionClient client) {
        // 1. 根据题型生成题面和答案，响应只携带题面及校验所需的标识。
        String captchaId = UUID.randomUUID().toString();
        CaptchaVO.CaptchaVOBuilder result = CaptchaVO.builder()
                .captchaId(captchaId)
                .expiresIn(CAPTCHA_SECONDS);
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

        // 2. 将答案与终端、题型一起保存，防止不同入口混用验证码。
        stringRedisTemplate.opsForValue().set(CAPTCHA + captchaId, client.getDevice() + ":" + type + ":" + answer,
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
    public void checkImageCaptcha(HttpServletRequest request, SessionClient client) {
        // 1. 先检查验证码标识，避免用无效标识查询缓存。
        String captchaId = request.getHeader("X-Captcha-Id");
        String code = request.getHeader("X-Captcha-Code");
        if (captchaId == null || !captchaId.matches("[0-9a-f-]{36}")) {
            throw new IllegalArgumentException("图形验证码标识不合法");
        }

        // 2. 取出答案时一起删除。即使两个请求同时到达，也只有一个能拿到答案。
        String storedCaptcha = stringRedisTemplate.opsForValue().getAndDelete(CAPTCHA + captchaId);
        if (code == null || !code.matches("[0-9]{6}")
                || !(client.getDevice() + ":image:" + code).equals(storedCaptcha)) {
            throw new IllegalArgumentException("图形验证码错误或已过期");
        }
    }

    /**
     * 按邮箱和用途发送邮件码。管理网页和手机共用后台登录用途。
     *
     * @param emailCodeDTO 邮箱和发码用途
     * @param client 请求终端
     * @param request 当前请求
     */
    @Override
    public void sendEmailCode(EmailCodeDTO emailCodeDTO, SessionClient client, HttpServletRequest request) {
        // 1. 先检查图形码。只有博客端可以申请注册码。
        checkImageCaptcha(request, client);
        boolean register = "REGISTER".equals(emailCodeDTO.getPurpose());
        if (register && client != SessionClient.BLOG) {
            throw new IllegalArgumentException("仅博客支持注册");
        }

        // 2. 公开接口只发注册或登录码，换绑邮箱要走单独的后台接口。
        String purpose = register ? "REGISTER" : loginPurpose(client);
        String title = register ? "博客注册" : client == SessionClient.BLOG ? "博客登录" : "后台登录";
        sendEmail(emailCodeDTO.getEmail(), purpose, title);
    }

    /**
     * 检查登录邮件码，验证成功后立即作废。
     *
     * @param email 归一化的邮箱
     * @param code 登录邮件码
     * @param client 登录终端
     */
    @Override
    public void checkLoginCode(String email, String code, SessionClient client) {
        if (!consumeCode(email, loginPurpose(client), code)) {
            throw AuthException.failed();
        }
    }

    /**
     * 向新邮箱发送换绑码。
     *
     * @param self 是否从个人中心换绑
     * @param operatorId 操作者 ID
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     */
    @Override
    public void sendChangeCode(boolean self, long operatorId, long userId, String email) {
        sendEmail(email, changePurpose(self, operatorId, userId), self ? "本人换绑邮箱" : "后台换绑邮箱");
    }

    /**
     * 核对换绑码，只允许申请人给指定账号使用一次。
     *
     * @param self 是否从个人中心换绑
     * @param operatorId 操作者 ID
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     * @param code 换绑验证码
     */
    @Override
    public void checkChangeCode(boolean self, long operatorId, long userId, String email, String code) {
        if (code == null || !code.matches("[0-9]{6}")
                || !consumeCode(email, changePurpose(self, operatorId, userId), code)) {
            throw AuthException.invalidEmailCode();
        }
    }

    /**
     * 三端共用本人用途，与后台管理用途分开。
     *
     * @param self 是否从个人中心换绑
     * @param operatorId 操作者 ID
     * @param userId 目标账号 ID
     * @return 换绑用途及账号标识
     */
    private String changePurpose(boolean self, long operatorId, long userId) {
        // 同时记住谁在操作、给谁换邮箱。换人操作或换目标账号，原来的码都不能用。
        return (self ? "SELF_CHANGE:" : "ADMIN_CHANGE:") + operatorId + ":" + userId;
    }

    /**
     * 按邮箱共用发信额度，邮件受理成功后才替换同一用途的旧码。
     *
     * @param email 归一化的邮箱
     * @param purpose 服务端确定的用途
     * @param title 邮件中展示的用途
     */
    private void sendEmail(String email, String purpose, String title) {
        // 1. 同一邮箱共用发信次数，切换终端或用途也不能绕过限制。
        String mailbox = DigestUtil.sha256Hex(email);
        rateLimitService.consumeTokensPerMinute("auth:send:" + mailbox, 3);

        // 2. 先发邮件。发送失败时，Redis 里上一次的验证码仍然有效到原来的过期时间。
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        mailSender.send(email, title + "验证码", "您的" + title + "验证码为 " + code + "，5 分钟内有效，请勿转发。");

        // 3. 发送成功后，只替换这个邮箱在当前用途下的验证码。
        stringRedisTemplate.opsForValue().set(EMAIL + purpose + ":" + mailbox, code, Duration.ofMinutes(5));
    }

    /**
     * 共享邮箱校验额度，只有用途和答案都匹配时才删除验证码。
     *
     * @param email 归一化的邮箱
     * @param purpose 服务端确定的用途
     * @param code 六位验证码
     * @return 是否成功消费
     */
    private boolean consumeCode(String email, String purpose, String code) {
        // 1. 按邮箱限制尝试次数，再按用途找到对应的验证码。
        String mailbox = DigestUtil.sha256Hex(email);
        rateLimitService.consumeTokensPerMinute("auth:verify:" + mailbox, 10);
        String key = EMAIL + purpose + ":" + mailbox;

        // 2. 让 Redis 一次完成比对和删除。输错时保留原码，输对后不能再用。
        return Long.valueOf(1).equals(stringRedisTemplate.execute(USE_CODE, List.of(key), code));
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
