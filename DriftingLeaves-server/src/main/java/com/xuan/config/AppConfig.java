package com.xuan.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.xuan.utils.IpUtil;
import org.lionsoul.ip2region.service.Config;
import org.lionsoul.ip2region.service.Ip2Region;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.format.datetime.standard.DateTimeFormatterFactory;

import java.io.InputStream;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 装配应用共用的时钟、日期格式、离线 IP 库和分页插件。
 */
@Configuration(proxyBeanMethods = false)
public class AppConfig {

    /**
     * 按数据库连接时区创建时钟，供业务取时和实体时间填充共用。
     *
     * @param zone 数据库连接时区
     * @return 使用指定时区的系统时钟
     */
    @Bean
    Clock databaseClock(@Value("${app.database-zone}") ZoneId zone) {
        return Clock.system(zone);
    }

    /**
     * 使用 Spring MVC 已绑定的格式配置，查询参数和 JSON 共用同一组严格格式化器。
     *
     * @param properties MVC 配置
     * @return 接口日期、时间和日期时间的统一读写格式
     */
    @Bean
    public ApiTimeFormats apiTimeFormats(WebMvcProperties properties) {
        WebMvcProperties.Format format = properties.getFormat();
        return new ApiTimeFormats(formatter(format.getDate()), formatter(format.getTime()), formatter(format.getDateTime()));
    }

    /**
     * 沿用 MVC 的严格日历解析，拒绝不存在的日期。
     *
     * @param pattern 全局格式
     * @return 可供多线程共用的格式化器
     */
    private DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterFactory(pattern).createDateTimeFormatter();
    }

    /**
     * 通过输入流加载地址库，兼容外部文件和可执行 JAR 中的资源。
     *
     * @param ipv4 IPv4 地址库资源
     * @param ipv6 IPv6 地址库资源
     * @return 使用内存缓存的双栈查询服务
     * @throws Exception 地址库无法读取或初始化失败时抛出
     */
    @Bean(destroyMethod = "close")
    Ip2Region ip2Region(@Value("${ip2region.ipv4}") Resource ipv4,
                        @Value("${ip2region.ipv6}") Resource ipv6) throws Exception {
        try (InputStream v4 = ipv4.getInputStream(); InputStream v6 = ipv6.getInputStream()) {
            return Ip2Region.create(
                    Config.custom().setCachePolicy(Config.BufferCache).setXdbInputStream(v4).asV4(),
                    Config.custom().setCachePolicy(Config.BufferCache).setXdbInputStream(v6).asV6());
        }
    }

    /** 复用由容器负责关闭的离线地址库。 */
    @Bean
    IpUtil ipUtil(Ip2Region ip2Region) {
        return new IpUtil(ip2Region);
    }

    /**
     * 为分页查询指定 MySQL 方言，由分页插件生成对应的 SQL。
     *
     * @return 包含分页插件的 MyBatis-Plus 拦截器
     */
    @Bean
    MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor mybatisPlusInterceptor = new MybatisPlusInterceptor();
        mybatisPlusInterceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return mybatisPlusInterceptor;
    }
}
