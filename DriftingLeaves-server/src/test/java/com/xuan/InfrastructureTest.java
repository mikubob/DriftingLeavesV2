package com.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.xuan.integration.geo.IpRegionResolver;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 基础组件集成测试 - 检查离线地址库、数据库连接池、分页插件和会话存储的装配情况。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InfrastructureTest {

    /**
     * 核对各业务包的服务接口与实际注入的实现，包含事务、缓存和异步代理。
     *
     * @param context 应用上下文
     * @throws ClassNotFoundException 服务缺少对应的业务接口
     */
    @Test
    void resolvesServicesByBusinessInterface(@Autowired ApplicationContext context) throws ClassNotFoundException {
        Map<String, Object> services = context.getBeansWithAnnotation(Service.class);
        assertThat(services).isNotEmpty();
        for (Object bean : services.values()) {
            // 从代理取得原始实现类，按接口取回的应是同一个 Spring Bean。
            Class<?> implementation = AopUtils.getTargetClass(bean);
            assertThat(implementation.getPackageName()).matches("com\\.xuan\\.service\\.[a-z]+\\.impl");
            assertThat(implementation.getSimpleName()).endsWith("ServiceImpl");
            String name = implementation.getName().replace(".impl.", ".I").replaceFirst("Impl$", "");
            Class<?> api = Class.forName(name);
            assertThat(api.isInterface()).isTrue();
            assertThat(context.getBean(api)).isSameAs(bean);
        }
    }

    /**
     * 验证两种 IP 地址的离线解析以及特殊地址的展示结果。
     *
     * @param ips 应用实际使用的 IP 查询工具
     */
    @Test
    void resolvesOfflineAddresses(@Autowired IpRegionResolver ips) {
        assertThat(ips.getGeoInfo("223.5.5.5")).containsEntry("country", "中国")
                .containsEntry("province", "浙江省").containsEntry("city", "杭州市");
        assertThat(ips.getIpLocation("2400:3200::1")).isEqualTo("浙江省 杭州市");
        assertThat(ips.getIpLocation("::1")).isEqualTo("本地");
        assertThat(ips.getIpLocation("192.168.1.1")).isEqualTo("内网");
        assertThat(ips.getIpLocation("example.com")).isEqualTo("未知");
    }

    /**
     * 检查 SQL 会话工厂使用的数据源和拦截器类型。
     *
     * @param factory 应用的 SQL 会话工厂
     */
    @Test
    void usesDruidAndMybatisPlus(@Autowired SqlSessionFactory factory) {
        Configuration configuration = factory.getConfiguration();
        assertThat(configuration.getEnvironment().getDataSource()).isInstanceOf(DruidDataSource.class);
        assertThat(configuration.getInterceptors()).hasAtLeastOneElementOfType(MybatisPlusInterceptor.class);
    }

    /**
     * 验证 Sa-Token 使用 Redis 会话存储实现，不发起实际的 Redis 读写。
     */
    @Test
    void saTokenUsesRedis() {
        assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
    }
}
