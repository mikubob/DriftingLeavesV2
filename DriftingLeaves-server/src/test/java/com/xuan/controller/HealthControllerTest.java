package com.xuan.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 健康检查接口测试 - 通过随机端口发起真实 HTTP 请求，校验状态码和响应结构。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthControllerTest {

    /**
     * 验证健康检查返回 HTTP 200、业务码 OK 和服务状态 UP。
     *
     * @param port 内嵌服务器的实际端口
     * @param builder Spring 自动配置的 HTTP 客户端构建器
     */
    @Test
    void healthReturnsSuccess(@LocalServerPort int port, @Autowired RestClient.Builder builder) {
        ResponseEntity<JsonNode> response = builder.build().get()
                .uri("http://localhost:{port}/api/health", port)
                .retrieve()
                .toEntity(JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.path("code").asString()).isEqualTo("OK");
        assertThat(body.at("/data/status").asString()).isEqualTo("UP");
    }
}
