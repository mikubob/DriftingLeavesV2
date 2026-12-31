package xyz.xuan.server.controller.admin;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.server.AuthorizationTestSupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证预置角色使用实际授权，变更在业务事务提交后生效
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Sql(scripts = {"/authorization.sql", "/role-grants.sql"}, statements = {
        "SET DB_CLOSE_DELAY -1",
        "DELETE FROM user_role WHERE user_id = 7 AND role_id != 1",
        "INSERT INTO permission (id, menu_id, permission_key, status) VALUES (41, 1, 'system:permission:delete', 1)",
        "INSERT INTO role_permission (role_id, permission_id) VALUES (1, 41)"
})
@Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class AdministratorAccessTest extends AuthorizationTestSupport {

    private final MockMvc mockMvc;
    private String admin;

    /**
     * 使用仅持有 ADMIN 角色的账号登录
     *
     * @throws Exception 登录失败
     */
    @BeforeEach
    void loginAdmin() throws Exception {
        admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
    }

    /**
     * 修改预置角色标识后保留原授权，停用后已有会话失去入口
     *
     * @throws Exception 请求失败
     */
    @Test
    void renameAndDisableRole() throws Exception {
        submit(put("/admin/roles/1"), """
                {"roleName":"站长","roleKey":"OWNER","orderNum":1}
                """).andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin))
                .andExpect(jsonPath("$.data.roles[0]").value("OWNER"));
        submit(put("/admin/roles/1/status"), "{\"status\":0}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isForbidden());
    }

    /**
     * 删除本人唯一角色后不能继续进入后台
     *
     * @throws Exception 请求失败
     */
    @Test
    void deleteOwnRole() throws Exception {
        submit(delete("/admin/roles"), "{\"ids\":[1]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isForbidden());
    }

    /**
     * 清空菜单不影响操作权限，清空权限后已有令牌和新登录均无后台访问权
     *
     * @throws Exception 请求失败
     */
    @Test
    void clearOwnGrants() throws Exception {
        submit(put("/admin/roles/1/menus"), "{\"menuIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/routes").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        submit(put("/admin/roles/1/permissions"), "{\"permissionIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isForbidden());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", " password "))
                .andExpect(status().isForbidden());
    }

    /**
     * 删除后台入口权限后，ADMIN 角色也不能绕过入口校验
     *
     * @throws Exception 请求失败
     */
    @Test
    void deleteAccessPermission() throws Exception {
        submit(delete("/admin/permissions"), "{\"ids\":[1]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", admin)).andExpect(status().isForbidden());
        mockMvc.perform(buildLoginRequest("/admin/auth/login", "admin", " password "))
                .andExpect(status().isForbidden());
    }

    /**
     * 使用当前后台令牌提交变更
     *
     * @param request 请求构造器
     * @param body    变更参数
     * @return 请求结果
     * @throws Exception 请求失败
     */
    private ResultActions submit(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.header("Authorization", admin).contentType("application/json").content(body));
    }
}
