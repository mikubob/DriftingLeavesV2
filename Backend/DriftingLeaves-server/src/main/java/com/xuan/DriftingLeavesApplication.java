package com.xuan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 后端唯一启动入口，从 com.xuan 根包扫描应用组件。 */
@SpringBootApplication
public class DriftingLeavesApplication {

    public static void main(String[] args) {
        SpringApplication.run(DriftingLeavesApplication.class, args);
    }
}
