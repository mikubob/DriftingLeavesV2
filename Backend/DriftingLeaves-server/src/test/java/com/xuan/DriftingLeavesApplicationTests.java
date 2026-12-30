package com.xuan;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.servlet.client.RestTestClient;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

// 即使开发机已配置连接信息，启动测试也只使用本地占位地址。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.url=jdbc:mysql://127.0.0.1:1/drifting_leaves_test",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1"
})
class DriftingLeavesApplicationTests {

    @Test
    void healthReturnsUpOverHttp(@LocalServerPort int port) {
        // 通过真实的内嵌 Tomcat 验证上下文路径和健康响应。
        RestTestClient client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        client.get().uri("/api/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void infrastructureLoadsWithoutDatabaseConnections(@Autowired DataSource dataSource,
                                                       @Autowired SqlSessionFactory sqlSessionFactory) {
        assertThat(dataSource).isInstanceOf(DruidDataSource.class);
        assertThat(((DruidDataSource) dataSource).getCreateCount()).isZero();
        assertThat(sqlSessionFactory.getConfiguration()).isInstanceOf(MybatisConfiguration.class);
        assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
    }
}
