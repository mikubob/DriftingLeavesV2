package xyz.xuan.server.config;

import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sa-Token 角色和权限查询测试
 */
@SpringBootTest(properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.url=jdbc:h2:mem:authorization;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1"
})
@Transactional
class SaTokenConfigTest {

    /**
     * 验证指定账号的授权范围、启停状态和跨角色去重
     */
    @Test
    @Sql(statements = {
            "CREATE TABLE `user` (id BIGINT PRIMARY KEY, status INT)",
            "CREATE TABLE `role` (id BIGINT PRIMARY KEY, role_key VARCHAR(64), status INT)",
            "CREATE TABLE permission (id BIGINT PRIMARY KEY, permission_key VARCHAR(100), status INT)",
            "CREATE TABLE user_role (user_id BIGINT, role_id BIGINT)",
            "CREATE TABLE role_permission (role_id BIGINT, permission_id BIGINT)",
            "INSERT INTO `user` VALUES (7, 1), (8, 0), (9, 1)",
            "INSERT INTO `role` VALUES (1, 'ADMIN', 1), (2, 'EDITOR', 1), (3, 'DISABLED', 0)",
            "INSERT INTO permission VALUES (1, 'admin:access', 1), (2, 'article:edit', 1), (3, 'article:delete', 0)",
            "INSERT INTO user_role VALUES (7, 1), (7, 2), (7, 3), (8, 1), (9, 2), (9, 3)",
            "INSERT INTO role_permission VALUES (1, 1), (1, 2), (2, 2), (2, 3), (3, 1)"
    })
    void queryAccountGrants() {
        assertThat(StpUtil.getRoleList("7")).containsExactlyInAnyOrder("ADMIN", "EDITOR");
        assertThat(StpUtil.getPermissionList(7L)).containsExactlyInAnyOrder("admin:access", "article:edit");
        assertThat(StpUtil.getRoleList(8L)).isEmpty();
        assertThat(StpUtil.getPermissionList("8")).isEmpty();
        assertThat(StpUtil.getPermissionList("9")).containsExactly("article:edit");
        assertThat(StpUtil.getPermissionList("18446744073709551623")).isEmpty();
    }
}
