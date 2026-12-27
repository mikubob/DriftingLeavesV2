package com.xuan.config;

import com.xuan.integration.geo.IpRegionResolver;
import org.lionsoul.ip2region.service.Config;
import org.lionsoul.ip2region.service.Ip2Region;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.InputStream;

/**
 * IP 归属地配置类 - 启动时加载两份离线地址库，容器关闭时释放查询资源。
 */
@Configuration(proxyBeanMethods = false)
public class Ip2RegionConfig {

    /**
     * 统一装配 IP 工具，复用应用管理的双栈地址库。
     *
     * @param ip2Region 共享的 IPv4 和 IPv6 离线地址库
     * @return 客户端 IP 和归属地查询工具
     */
    @Bean
    IpRegionResolver ipRegionResolver(Ip2Region ip2Region) {
        return new IpRegionResolver(ip2Region);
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
}
