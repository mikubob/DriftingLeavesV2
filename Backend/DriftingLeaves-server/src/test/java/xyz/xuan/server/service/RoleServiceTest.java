package xyz.xuan.server.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.RoleQueryDTO;
import xyz.xuan.pojo.vo.admin.RoleDetailVO;
import xyz.xuan.pojo.vo.admin.RoleVO;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * 角色分页与授权关联查询
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:role_queries;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE `role` (id BIGINT PRIMARY KEY, role_name VARCHAR, role_key VARCHAR, status INT, "
                + "order_num INT, remark VARCHAR, create_time TIMESTAMP, update_time TIMESTAMP)",
        "CREATE TABLE `user` (id BIGINT PRIMARY KEY)",
        "CREATE TABLE permission (id BIGINT PRIMARY KEY)",
        "CREATE TABLE user_role (id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, role_id BIGINT)",
        "CREATE TABLE role_permission (id BIGINT AUTO_INCREMENT PRIMARY KEY, role_id BIGINT, permission_id BIGINT)",
        "CREATE TABLE role_menu (id BIGINT PRIMARY KEY, role_id BIGINT, menu_id BIGINT)",
        "INSERT INTO `role` (id, role_name, status, order_num) VALUES (1, '读者', 1, 2), (2, '编辑', 0, 1)",
        "INSERT INTO `user` VALUES (7)",
        "INSERT INTO permission VALUES (3), (4)",
        "INSERT INTO role_menu VALUES (1, 1, 6), (2, 1, 5)"
})
@Sql(statements = "DROP TABLE role_menu, role_permission, user_role, permission, `user`, `role`",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class RoleServiceTest {

    @Autowired
    private RoleService roleService;

    @Autowired
    private UserRoleService userRoleService;

    /**
     * 转换为角色列表项时保留排序、总数和空页
     */
    @Test
    void shouldKeepTotalAndOrderAcrossPages() {
        RoleQueryDTO roleQuery = new RoleQueryDTO();
        roleQuery.setPageSize(1);
        PageResult<RoleVO> firstPage = roleService.getRolePage(roleQuery);
        assertThat(firstPage.getTotal()).isEqualTo(2);
        assertThat(firstPage.getRows()).extracting(RoleVO::getRoleName).containsExactly("编辑");

        roleQuery.setPageNum(3);
        PageResult<RoleVO> emptyPage = roleService.getRolePage(roleQuery);
        assertThat(emptyPage.getTotal()).isEqualTo(2);
        assertThat(emptyPage.getRows()).isEmpty();
    }

    /**
     * 重复授权只保存一次，新增项缺失时保留原授权，关联 ID 按升序返回
     */
    @Test
    void shouldValidateOnlyDistinctNewGrants() {
        StpLogic admin = mock(StpLogic.class);
        try (MockedStatic<SaManager> sessions = mockStatic(SaManager.class)) {
            sessions.when(() -> SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE)).thenReturn(admin);
            userRoleService.setUserRoles(7L, List.of(2L, 1L, 2L));
            roleService.setRolePermissions(1L, List.of(4L, 3L, 4L));
            BusinessException roleError = catchThrowableOfType(BusinessException.class,
                    () -> userRoleService.setUserRoles(7L, List.of(99L)));
            BusinessException permissionError = catchThrowableOfType(BusinessException.class,
                    () -> roleService.setRolePermissions(1L, List.of(99L)));
            assertThat(roleError.getCode()).isEqualTo(404);
            assertThat(permissionError.getCode()).isEqualTo(404);
        }

        RoleDetailVO role = roleService.getRoleDetail(1L);
        List<Long> roleIds = userRoleService.getRoleIdsByUserId(7L);
        assertThat(role.getMenuIds()).containsExactly(5L, 6L);
        assertThat(role.getPermissionIds()).containsExactly(3L, 4L);
        assertThat(roleIds).containsExactly(1L, 2L);

        roleService.deleteRoles(List.of(1L, 99L));
        List<Long> remainingIds = userRoleService.getRoleIdsByUserId(7L);
        assertThat(remainingIds).containsExactly(2L);
    }
}
