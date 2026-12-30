package xyz.xuan.server.config;

import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.convert.Convert;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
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
     * 博客会话，供 StpUtil 和未指定类型的鉴权注解使用
     */
    @Bean
    @Primary
    public StpLogic blogStpLogic() {
        return new StpLogic("blog");
    }

    /**
     * 后台独立会话
     */
    @Bean
    public StpLogic adminStpLogic() {
        return new StpLogic("admin");
    }

    /**
     * 配置访问权限
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        StpLogic admin = adminStpLogic();
        registry.addInterceptor(authorize(blogStpLogic()::checkLogin))
                .addPathPatterns("/me", "/me/**", "/auth/logout");
        registry.addInterceptor(authorize(admin::checkLogin))
                .addPathPatterns("/admin/auth/logout");
        registry.addInterceptor(authorize(() -> admin.checkPermission("admin:access")))
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/auth/login", "/admin/auth/logout");

        // 通过入口校验后再检查接口注解
        registry.addInterceptor(new SaInterceptor());
    }

    /**
     * 校验控制器请求，跳过跨域预检
     *
     * @param check 校验规则
     * @return 路径拦截器
     */
    private SaInterceptor authorize(Runnable check) {
        return new SaInterceptor(handler -> {
            if (handler instanceof HandlerMethod) {
                check.run();
            }
        }).isAnnotation(false);
    }

    /**
     * 查询用户权限
     *
     * @param loginId   用户 ID
     * @param loginType 账号类型
     * @return 权限码列表
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = getUserId(loginId);
        if (userId != null) {
            return permissionService.getPermissionListByUserId(userId);
        }
        return List.of();
    }

    /**
     * 查询用户角色
     *
     * @param loginId   用户 ID
     * @param loginType 账号类型
     * @return 角色标识列表
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = getUserId(loginId);
        if (userId != null) {
            return roleService.getRoleListByUserId(userId);
        }
        return List.of();
    }

    /**
     * 解析回调指定的用户 ID
     *
     * @param loginId 登录标识
     * @return 正整数用户 ID，格式无效时返回空值
     */
    private Long getUserId(Object loginId) {
        String value = String.valueOf(loginId);
        Long userId = Convert.toLong(value);
        if (userId == null || userId <= 0) {
            return null;
        }
        // 避免 Hutool 将 7xyz 等标识解析为其他账号的 ID
        if (!userId.toString().equals(value)) {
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
     * @param environment 运行环境
     * @return Sa-Token 会话存储
     */
    @Bean
    @Primary
    public SaTokenDaoForRedisTemplate sessionStore(@Value("${app.environment}") String environment) {
        return new SaTokenDaoForRedisTemplate() {
            /**
             * 添加会话键前缀
             *
             * @param key 原始键名
             * @return 带环境前缀的键名
             */
            @Override
            public String wrapKey(String key) {
                return "dl:" + environment + ":session:" + key;
            }
        };
    }
}
