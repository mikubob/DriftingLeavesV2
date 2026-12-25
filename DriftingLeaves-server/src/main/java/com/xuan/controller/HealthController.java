package com.xuan.controller;

import com.xuan.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 应用存活检查接口。
 */
@RestController
public class HealthController {

    /**
     * 确认应用可以响应 HTTP 请求，不检查数据库和 Redis。
     *
     * @return 应用运行状态
     */
    @GetMapping("/health")
    public Result<Map<String, String>> health() {
        return Result.ok(Map.of("status", "UP"));
    }
}
