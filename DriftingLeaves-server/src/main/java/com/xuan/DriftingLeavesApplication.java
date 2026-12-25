package com.xuan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 博客后端启动类 - 从 com.xuan 包开始扫描各模块中的 Spring 组件。
 */
@EnableAsync
@EnableCaching
@SpringBootApplication
public class DriftingLeavesApplication {

    /**
     * 启动 Spring Boot 应用和内嵌 Web 服务。
     *
     * @param args 命令行启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(DriftingLeavesApplication.class, args);
    }
}
