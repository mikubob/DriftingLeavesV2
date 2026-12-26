package com.xuan.aspect;

import com.xuan.annotation.RateLimit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 仅在指定独立测试 Redis 端口时执行，避免消耗业务全局桶的令牌。 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@SpringBootTest(properties = {"spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0"})
@Import(RateLimitTest.TestController.class)
class RateLimitTest {
    private MockMvc mvc;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void isolatesClientsAndReturnsRetryAfter() throws Exception {
        mvc.perform(get("/ip")).andExpect(status().isOk());
        mvc.perform(get("/ip")).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.msg").value("稍后再试"));
        mvc.perform(get("/ip").with(request -> {
            request.setRemoteAddr("192.0.2.1");
            return request;
        })).andExpect(status().isOk());
    }

    @Test
    void sharesGlobalBucketAcrossMethods() throws Exception {
        mvc.perform(get("/first")).andExpect(status().isOk());
        mvc.perform(get("/second")).andExpect(status().isTooManyRequests());
        mvc.perform(get("/open")).andExpect(status().isOk());
    }

    @Test
    void consumesAtomically() throws Exception {
        // 同一接口的 20 个请求竞争 3 个令牌，验证 Redis 原子扣减不会超发。
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> results = IntStream.range(0, 20).mapToObj(i -> pool.submit(() ->
                    mvc.perform(get("/burst")).andReturn().getResponse().getStatus())).toList();
            int accepted = 0;
            for (Future<Integer> result : results) {
                int status = result.get();
                assertThat(status).isIn(200, 429);
                if (status == 200) {
                    accepted++;
                }
            }
            assertThat(accepted).isEqualTo(3);
        }
    }

    @Test
    void refillsBeforeBucketIsFull() throws Exception {
        mvc.perform(get("/refill")).andExpect(status().isOk());
        mvc.perform(get("/refill")).andExpect(status().isOk());
        mvc.perform(get("/refill")).andExpect(status().isTooManyRequests());
        await().atMost(3, TimeUnit.SECONDS).until(() ->
                mvc.perform(get("/refill")).andReturn().getResponse().getStatus() == 200);
    }

    /** 将各类限流策略隔离到测试上下文，避免注册到实际应用。 */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class TestController {
        @GetMapping("/ip")
        @RateLimit(tokens = 1, burstCapacity = 1, timeWindow = 5, message = "稍后再试")
        public String ip() { return "ok"; }

        @GetMapping("/first")
        @RateLimit(type = RateLimit.Type.GLOBAL, tokens = 1, burstCapacity = 1, timeWindow = 5)
        public String first() { return "ok"; }

        @GetMapping("/second")
        @RateLimit(type = RateLimit.Type.GLOBAL, tokens = 1, burstCapacity = 1, timeWindow = 5)
        public String second() { return "ok"; }

        @GetMapping("/burst")
        @RateLimit(type = RateLimit.Type.ENDPOINT, tokens = 1, burstCapacity = 3, timeWindow = 5)
        public String burst() { return "ok"; }

        @GetMapping("/refill")
        @RateLimit(tokens = 1, burstCapacity = 2)
        public String refill() { return "ok"; }

        @GetMapping("/open")
        public String open() { return "ok"; }
    }
}
