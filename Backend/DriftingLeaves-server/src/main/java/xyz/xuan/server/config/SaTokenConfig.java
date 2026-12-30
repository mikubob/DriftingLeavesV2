package xyz.xuan.server.config;

import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Sa-Token 认证与授权配置
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer, StpInterface {

    /**
     * 配置访问权限
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorize(StpUtil::checkLogin))
                .addPathPatterns("/me", "/me/**", "/auth/logout");
        registry.addInterceptor(authorize(() -> StpUtil.checkPermission("admin:access")))
                .addPathPatterns("/admin/**");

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
        // TODO 权限模块完成后，复用角色权限和权限 Mapper 查询有效权限码并去重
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
        // TODO 角色模块完成后，复用用户角色和角色 Mapper 查询已启用的角色
        return List.of();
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
