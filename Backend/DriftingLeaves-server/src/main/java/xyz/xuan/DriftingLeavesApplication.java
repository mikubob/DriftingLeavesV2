package xyz.xuan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 项目启动类
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DriftingLeavesApplication {

    /**
     * 启动应用
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(DriftingLeavesApplication.class, args);
    }
}
