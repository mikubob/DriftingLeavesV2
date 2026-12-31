package xyz.xuan.server.controller.admin;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.entity.RoleMenu;
import xyz.xuan.pojo.entity.RolePermission;
import xyz.xuan.pojo.entity.UserRole;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.service.RoleMenuService;
import xyz.xuan.server.service.RolePermissionService;
import xyz.xuan.server.service.UserRoleService;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台角色管理和多角色授权测试
 */
@Sql({"/authorization.sql", "/role-grants.sql"})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class RoleControllerTest extends AuthorizationTestSupport {

    private final MockMvc mockMvc;
    private String admin;

    /**
     * 创建管理员会话
     *
     * @throws Exception 登录失败
     */
    @BeforeEach
    void loginAdmin() throws Exception {
        admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
    }

    /**
     * 验证角色分页排序和列表权限下的条件筛选
     *
     * @throws Exception 请求失败
     */
    @Test
    void searchRoles() throws Exception {
        mockMvc.perform(get("/admin/roles").header("Authorization", admin)
                        .param("pageNum", "2").param("pageSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.rows[0].id").value(3))
                .andExpect(jsonPath("$.data.rows[1].id").value(4))
                .andExpect(jsonPath("$.data.rows[0].menuIds").doesNotHaveJsonPath());

        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get("/admin/roles").header("Authorization", author).param("keyword", "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
        mockMvc.perform(get("/admin/roles").header("Authorization", author).param("keyword", " AUTH "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].roleName").value("作者"));
        mockMvc.perform(get("/admin/roles").header("Authorization", author)
                        .param("keyword", "角色").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].id").value(3));
        mockMvc.perform(get("/admin/roles/2").header("Authorization", author))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证角色创建时的默认状态和标识唯一性，以及编辑时的状态和备注
     *
     * @throws Exception 请求失败
     */
    @Test
    void editRole() throws Exception {
        String role = """
                {"roleName":" 校对员 ","roleKey":" PROOFREADER ","orderNum":4,"remark":"校对"}
                """;
        String response = submit(post("/admin/roles"), admin, role)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isNumber())
                .andReturn().getResponse().getContentAsString();
        Long roleId = JsonMapper.shared().readTree(response).at("/data").asLong();
        String path = "/admin/roles/" + roleId;
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(jsonPath("$.data.roleName").value("校对员"))
                .andExpect(jsonPath("$.data.roleKey").value("PROOFREADER"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.menuIds").isEmpty())
                .andExpect(jsonPath("$.data.permissionIds").isEmpty())
                .andExpect(jsonPath("$.data.createTime").isString());
        submit(put(path + "/status"), admin, "{\"status\":0}").andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(jsonPath("$.data.remark").value("校对"));
        submit(put(path), admin, """
                {"roleName":"编辑","roleKey":"EDITOR","orderNum":5,"remark":null}
                """).andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", admin))
                .andExpect(jsonPath("$.data.roleKey").value("EDITOR"))
                .andExpect(jsonPath("$.data.status").value(0))
                .andExpect(jsonPath("$.data.remark").isEmpty());
        submit(post("/admin/roles"), admin, role.replace("PROOFREADER", "ADMIN"))
                .andExpect(status().isConflict());
    }

    /**
     * 验证角色变更回滚后仍可查询操作日志
     *
     * @param transactionManager  测试事务管理器
     * @param operationLogService 操作日志服务
     * @throws Exception 请求失败
     */
    @Test
    void retainLogsAfterRollback(@Autowired PlatformTransactionManager transactionManager,
                                 @Autowired OperationLogService operationLogService) throws Exception {
        DefaultTransactionDefinition definition =
                new DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_NESTED);
        TransactionStatus changes = transactionManager.getTransaction(definition);
        try {
            submit(put("/admin/roles/2/status"), admin, "{\"status\":0}").andExpect(status().isOk());
            mockMvc.perform(get("/admin/roles/2").header("Authorization", admin))
                    .andExpect(jsonPath("$.data.status").value(0));
            submit(delete("/admin/roles"), admin, "{\"ids\":[3,4]}").andExpect(status().isOk());
        } finally {
            transactionManager.rollback(changes);
        }

        mockMvc.perform(get("/admin/roles/2").header("Authorization", admin))
                .andExpect(jsonPath("$.data.status").value(1));
        List<OperationLog> logs = operationLogService.lambdaQuery()
                .orderByAsc(OperationLog::getId)
                .list();
        assertThat(logs).extracting(OperationLog::getTargetId).containsExactly("2", null);
        assertThat(logs).extracting(OperationLog::getAction).containsExactly("启停", "删除");
    }

    /**
     * 验证菜单授权包含父目录、自动去重且不影响动作权限
     *
     * @throws Exception 请求失败
     */
    @Test
    void setMenus() throws Exception {
        String path = "/admin/roles/2/menus";
        submit(put(path), admin, "{\"menuIds\":[31,3,31,4]}").andExpect(status().isOk());
        submit(put(path), admin, "{\"menuIds\":[31]}").andExpect(status().isBadRequest());
        submit(put(path), admin, "{\"menuIds\":[3,99]}").andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/roles/2").header("Authorization", admin))
                .andExpect(jsonPath("$.data.menuIds", contains(3, 4, 31)))
                .andExpect(jsonPath("$.data.permissionIds", contains(1, 2, 3, 11, 19)));

        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(get("/admin/routes").header("Authorization", author))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].children[0].id").value(31));
        submit(put(path), author, "{\"menuIds\":[]}").andExpect(status().isForbidden());
        submit(put(path), admin, "{\"menuIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/routes").header("Authorization", author))
                .andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(get("/admin/probe").header("Authorization", author)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/routes").header("Authorization", admin))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(1));
    }

    /**
     * 同时增减菜单时保留未变更的关联，调换顺序或重复提交也不重建记录
     *
     * @param roleMenuService 角色菜单关联服务
     * @throws Exception 请求失败
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Sql(scripts = {"/authorization.sql", "/role-grants.sql"}, statements = "SET DB_CLOSE_DELAY -1")
    @Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void retainUnchangedMenuGrants(@Autowired RoleMenuService roleMenuService) throws Exception {
        String path = "/admin/roles/2/menus";
        List<RoleMenu> retained = roleMenuService.lambdaQuery()
                .eq(RoleMenu::getRoleId, 2L)
                .in(RoleMenu::getMenuId, 3L, 31L)
                .list();

        submit(put(path), admin, "{\"menuIds\":[3,31,5]}").andExpect(status().isOk());
        List<RoleMenu> updated = roleMenuService.lambdaQuery()
                .eq(RoleMenu::getRoleId, 2L)
                .list();
        assertThat(retained).hasSize(2);
        assertThat(updated).containsAll(retained);
        assertThat(updated).extracting(RoleMenu::getMenuId).containsExactlyInAnyOrder(3L, 31L, 5L);

        submit(put(path), admin, "{\"menuIds\":[5,31,3,5]}").andExpect(status().isOk());
        List<RoleMenu> resubmitted = roleMenuService.lambdaQuery()
                .eq(RoleMenu::getRoleId, 2L)
                .list();
        assertThat(resubmitted).containsExactlyInAnyOrderElementsOf(updated);
    }

    /**
     * 验证同时增减授权时需要授予和撤销两项权限
     *
     * @throws Exception 请求失败
     */
    @Test
    void checkGrantChangesBeforeWriting() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String reader = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "reader");
        String path = "/admin/roles/3/permissions";
        submit(put(path), author, "{\"permissionIds\":[1,2,2]}").andExpect(status().isOk());
        submit(put(path), author, "{\"permissionIds\":[1,3]}").andExpect(status().isForbidden());
        submit(put(path), reader, "{\"permissionIds\":[1,3]}").andExpect(status().isForbidden());
        submit(put(path), admin, "{\"permissionIds\":[99]}").andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/roles/3").header("Authorization", admin))
                .andExpect(jsonPath("$.data.permissionIds", contains(1, 2)));
        submit(put(path), admin, "{\"permissionIds\":[2,3]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/roles/3").header("Authorization", admin))
                .andExpect(jsonPath("$.data.permissionIds", contains(2, 3)));
        submit(put(path), reader, "{\"permissionIds\":[]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/roles/3").header("Authorization", admin))
                .andExpect(jsonPath("$.data.permissionIds").isEmpty());
    }

    /**
     * 验证授权未变化时仍需具备授予或撤销权限之一
     *
     * @throws Exception 请求失败
     */
    @Test
    void checkUnchangedGrants() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        String path = "/admin/roles/3/permissions";
        String grants = "{\"permissionIds\":[1]}";
        submit(put(path), author, grants).andExpect(status().isOk());
        submit(put("/admin/roles/2/permissions"), admin, grants).andExpect(status().isOk());
        submit(put(path), author, grants).andExpect(status().isForbidden());
    }

    /**
     * 验证角色启停和授权变更对已有会话的影响
     *
     * @throws Exception 请求失败
     */
    @Test
    void mergeGrantsAcrossRoles() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        submit(put("/admin/roles/2/status"), admin, "{\"status\":0}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/me").header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/probe").header("Authorization", admin)).andExpect(status().isOk());
        submit(put("/admin/roles/2/status"), admin, "{\"status\":1}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").header("Authorization", author)).andExpect(status().isOk());
        submit(put("/admin/roles/2/permissions"), admin, "{\"permissionIds\":[1]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/probe").header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/probe").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/routes").header("Authorization", author))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    /**
     * 验证批量删除角色时的关联清理范围
     *
     * @param userRoleService       用户角色关联服务
     * @param roleMenuService       角色菜单关联服务
     * @param rolePermissionService 角色权限关联服务
     * @throws Exception 请求失败
     */
    @Test
    void deleteRoles(@Autowired UserRoleService userRoleService, @Autowired RoleMenuService roleMenuService,
                     @Autowired RolePermissionService rolePermissionService) throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        submit(delete("/admin/roles"), admin, "{\"ids\":[2,3,2,99]}").andExpect(status().isOk());
        submit(delete("/admin/roles"), admin, "{\"ids\":[2]}").andExpect(status().isOk());
        mockMvc.perform(get("/admin/roles/2").header("Authorization", admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/me").header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/probe").header("Authorization", admin)).andExpect(status().isOk());
        boolean hasUsers = userRoleService.lambdaQuery().in(UserRole::getRoleId, 2L, 3L).exists();
        boolean hasMenus = roleMenuService.lambdaQuery().in(RoleMenu::getRoleId, 2L, 3L).exists();
        boolean hasPermissions = rolePermissionService.lambdaQuery().in(RolePermission::getRoleId, 2L, 3L).exists();
        assertThat(hasUsers).isFalse();
        assertThat(hasMenus).isFalse();
        assertThat(hasPermissions).isFalse();
    }

    /**
     * 验证角色批量删除的数量限制和授权请求的参数约束
     *
     * @throws Exception 请求失败
     */
    @Test
    void validateRoleRequests() throws Exception {
        String manyIds = String.join(",", Collections.nCopies(101, "1"));
        submit(delete("/admin/roles"), admin, "{\"ids\":[" + manyIds + "]}").andExpect(status().isBadRequest());
        submit(put("/admin/roles/2/menus"), admin, "{\"menuIds\":[" + manyIds + "]}").andExpect(status().isOk());
        submit(put("/admin/roles/2/permissions"), admin, "{}").andExpect(status().isBadRequest());
        submit(put("/admin/roles/2/menus"), admin, "{\"menuIds\":[null]}").andExpect(status().isBadRequest());
        submit(put("/admin/roles/2/permissions"), admin, "{\"permissionIds\":[0]}").andExpect(status().isBadRequest());
        submit(put("/admin/roles/99/menus"), admin, "{\"menuIds\":[]}").andExpect(status().isNotFound());
        submit(put("/admin/roles/99/status"), admin, "{\"status\":0}").andExpect(status().isNotFound());
        submit(put("/admin/roles/2/status"), admin, "{\"status\":2}").andExpect(status().isBadRequest());
        submit(post("/admin/roles"), admin, "{}").andExpect(status().isBadRequest());
    }

    /**
     * 使用指定的后台令牌提交角色变更
     *
     * @param request       请求构造器
     * @param authorization 认证请求头
     * @param body          JSON 请求体
     * @return 响应断言入口
     * @throws Exception 模拟请求失败
     */
    private ResultActions submit(MockHttpServletRequestBuilder request, String authorization, String body) throws Exception {
        return mockMvc.perform(request.header("Authorization", authorization).contentType("application/json").content(body));
    }
}
