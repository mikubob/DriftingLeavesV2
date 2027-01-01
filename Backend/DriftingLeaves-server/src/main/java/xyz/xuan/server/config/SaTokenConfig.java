package xyz.xuan.server.config;

import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.convert.Convert;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.RedisConstants;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.server.service.PermissionService;
import xyz.xuan.server.service.RoleService;

import java.util.List;

/**
 * Sa-Token 认证与授权配置
 */
@Configuration
@RequiredArgsConstructor
public class SaTokenConfig implements WebMvcConfigurer, StpInterface {

    private final PermissionService permissionService;
    private final RoleService roleService;

    /**
     * 配置默认的博客会话
     *
     * @return 博客会话管理对象
     */
    @Bean
    @Primary
    public StpLogic blogStpLogic() {
        return new StpLogic(LoginEntryEnum.BLOG.getLoginType());
    }

    /**
     * 配置独立的后台会话
     *
     * @return 后台会话管理对象
     */
    @Bean
    public StpLogic adminStpLogic() {
        return new StpLogic(LoginEntryEnum.ADMIN.getLoginType());
    }

    /**
     * 按请求路径校验登录状态和后台入口权限
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        StpLogic adminStpLogic = adminStpLogic();
        registry.addInterceptor(createAccessInterceptor(blogStpLogic()::checkLogin))
                .addPathPatterns("/me", "/me/**", "/auth/logout", "/blog/articles/*/like");
        registry.addInterceptor(createAccessInterceptor(adminStpLogic::checkLogin))
                .addPathPatterns("/admin/auth/logout");
        registry.addInterceptor(createAccessInterceptor(
                        () -> adminStpLogic.checkPermission(AuthConstants.ADMIN_ACCESS)))
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/auth/login", "/admin/auth/logout");

        // 通过入口校验后再检查接口注解
        registry.addInterceptor(new SaInterceptor());
    }

    /**
     * 仅对控制器方法执行入口校验
     *
     * @param accessCheck 校验规则
     * @return 路径拦截器
     */
    private SaInterceptor createAccessInterceptor(Runnable accessCheck) {
        return new SaInterceptor(handler -> {
            if (handler instanceof HandlerMethod) {
                accessCheck.run();
            }
        }).isAnnotation(false);
    }

    /**
     * 查询用户的有效权限码
     *
     * @param loginId   用户 ID
     * @param loginType 账号类型
     * @return 权限码列表
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = parseUserId(loginId);
        if (userId != null) {
            return permissionService.getPermissionKeysByUserId(userId);
        }
        return List.of();
    }

    /**
     * 查询用户的有效角色标识
     *
     * @param loginId   用户 ID
     * @param loginType 账号类型
     * @return 角色标识列表
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = parseUserId(loginId);
        if (userId != null) {
            return roleService.getRoleKeysByUserId(userId);
        }
        return List.of();
    }

    /**
     * 将会话登录标识解析为用户 ID
     *
     * @param loginId 登录标识
     * @return 正整数用户 ID，格式无效时返回空值
     */
    private Long parseUserId(Object loginId) {
        if (loginId instanceof Long userId && userId > 0) {
            return userId;
        }
        if (!(loginId instanceof String loginIdText)) {
            return null;
        }

        Long userId = Convert.toLong(loginIdText);
        if (userId == null || userId <= 0) {
            return null;
        }
        // 文本标识必须与用户 ID 的十进制表示完全一致
        String canonicalId = userId.toString();
        if (!canonicalId.equals(loginIdText)) {
            return null;
        }
        return userId;
    }

    /**
     * 创建密码编码器
     *
     * @return BCrypt 密码编码器
     */
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 配置 Redis 会话存储
     *
     * @return Sa-Token 会话存储
     */
    @Bean
    @Primary
    public SaTokenDaoForRedisTemplate sessionStore() {
        return new SaTokenDaoForRedisTemplate() {
            /**
             * 添加会话键前缀
             *
             * @param key 原始键名
             * @return 带会话前缀的键名
             */
            @Override
            public String wrapKey(String key) {
                return RedisConstants.SESSION + key;
            }
        };
    }
}
