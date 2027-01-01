package xyz.xuan.server.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.vo.admin.FriendLinkGroupVO;
import xyz.xuan.server.mapper.FriendLinkMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 在独立内存库验证友链分组的排序、重名和关联处理
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:friend_link_group;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE friend_link_group (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(64) UNIQUE, "
                + "order_num INT DEFAULT 0, create_time TIMESTAMP, update_time TIMESTAMP)",
        "CREATE TABLE friend_link (id BIGINT PRIMARY KEY, group_id BIGINT, status INT, is_visible INT, order_num INT)",
        "INSERT INTO friend_link_group (name) VALUES ('技术'), ('生活'), ('旅行')",
        "INSERT INTO friend_link VALUES (1, 1, 0, 1, 3), (2, 1, 1, 0, 2), (3, 2, 1, 1, 1), (4, 3, 1, 1, 0)"
})
@Sql(statements = "DROP TABLE friend_link, friend_link_group", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class FriendLinkGroupServiceTest {

    @Autowired
    private FriendLinkGroupService friendLinkGroupService;

    @Autowired
    private FriendLinkMapper friendLinkMapper;

    /**
     * 新增使用默认顺序，新增和改名都按去除首尾空白后的名称判重
     */
    @Test
    void shouldRejectDuplicateNames() {
        Long friendLinkGroupId = friendLinkGroupService.addFriendLinkGroup(" 摄影 ");
        BusinessException addError = catchThrowableOfType(BusinessException.class,
                () -> friendLinkGroupService.addFriendLinkGroup("摄影"));
        BusinessException updateError = catchThrowableOfType(BusinessException.class,
                () -> friendLinkGroupService.updateFriendLinkGroup(friendLinkGroupId, " 技术 "));

        assertThat(addError.getCode()).isEqualTo(409);
        assertThat(updateError.getCode()).isEqualTo(409);
        List<FriendLinkGroupVO> groups = friendLinkGroupService.getFriendLinkGroups();
        assertThat(groups).extracting(FriendLinkGroupVO::getId, FriendLinkGroupVO::getName, FriendLinkGroupVO::getOrderNum)
                .containsExactly(tuple(1L, "技术", 0), tuple(2L, "生活", 0), tuple(3L, "旅行", 0),
                        tuple(friendLinkGroupId, "摄影", 0));
    }

    /**
     * 改名保留排序，同序按 ID 升序，缺少目标时回滚已写入的排序项
     */
    @Test
    void shouldKeepOrderOnRenameAndRollBackIncompleteOrder() {
        OrderItemDTO first = new OrderItemDTO();
        first.setId(1L);
        first.setOrderNum(5);
        friendLinkGroupService.updateFriendLinkGroupOrder(List.of(first));
        friendLinkGroupService.updateFriendLinkGroup(1L, " 开发 ");

        first.setOrderNum(-1);
        OrderItemDTO missing = new OrderItemDTO();
        missing.setId(99L);
        missing.setOrderNum(2);
        BusinessException orderError = catchThrowableOfType(BusinessException.class,
                () -> friendLinkGroupService.updateFriendLinkGroupOrder(List.of(first, missing)));

        assertThat(orderError.getCode()).isEqualTo(404);
        List<FriendLinkGroupVO> groups = friendLinkGroupService.getFriendLinkGroups();
        assertThat(groups).extracting(FriendLinkGroupVO::getId, FriendLinkGroupVO::getName, FriendLinkGroupVO::getOrderNum)
                .containsExactly(tuple(2L, "生活", 0), tuple(3L, "旅行", 0), tuple(1L, "开发", 5));
    }

    /**
     * 删除多个分组只解除目标关联，保留待审、隐藏和可见友链的状态与组内顺序
     */
    @Test
    void shouldUngroupOnlyLinksInDeletedGroups() {
        friendLinkGroupService.deleteFriendLinkGroups(List.of(1L, 2L, 1L, 99L));

        List<FriendLinkGroupVO> groups = friendLinkGroupService.getFriendLinkGroups();
        assertThat(groups).extracting(FriendLinkGroupVO::getId).containsExactly(3L);
        List<FriendLink> friendLinks = friendLinkMapper.selectList(Wrappers.<FriendLink>lambdaQuery()
                .select(FriendLink::getId, FriendLink::getGroupId, FriendLink::getStatus,
                        FriendLink::getIsVisible, FriendLink::getOrderNum)
                .orderByAsc(FriendLink::getId));
        assertThat(friendLinks).extracting(FriendLink::getId, FriendLink::getGroupId, FriendLink::getStatus,
                        FriendLink::getIsVisible, FriendLink::getOrderNum)
                .containsExactly(tuple(1L, null, 0, 1, 3), tuple(2L, null, 1, 0, 2),
                        tuple(3L, null, 1, 1, 1), tuple(4L, 3L, 1, 1, 0));
    }
}
