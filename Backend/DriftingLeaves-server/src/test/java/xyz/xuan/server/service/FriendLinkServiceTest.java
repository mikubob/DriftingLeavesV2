package xyz.xuan.server.service;

import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.FriendLinkDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkQueryDTO;
import xyz.xuan.pojo.dto.blog.FriendLinkApplyDTO;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.FriendLinkDetailVO;
import xyz.xuan.pojo.vo.admin.FriendLinkListVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkGroupVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkVO;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证友链申请、批量审核和两端展示范围
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:friend_link;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE `user` (id BIGINT PRIMARY KEY, email VARCHAR, email_verified_time TIMESTAMP, status INT)",
        "INSERT INTO `user` VALUES (7, 'a@example.com', CURRENT_TIMESTAMP, 1), (8, 'b@example.com', NULL, 1)",
        "CREATE TABLE friend_link_group (id BIGINT PRIMARY KEY, name VARCHAR, order_num INT, "
                + "create_time TIMESTAMP, update_time TIMESTAMP)",
        "INSERT INTO friend_link_group (id, name, order_num) VALUES (1, '技术', 2), (2, '生活', 1), (3, '摄影', 0)",
        """
        CREATE TABLE friend_link (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, group_id BIGINT, name VARCHAR, url VARCHAR,
            description VARCHAR, logo VARCHAR, status INT DEFAULT 0, is_visible INT DEFAULT 1,
            order_num INT DEFAULT 0, create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        """
        INSERT INTO friend_link (user_id, group_id, name, logo, status, is_visible, order_num) VALUES
            (7, 1, '申请甲', NULL, 0, 1, 3), (8, 3, '申请乙', NULL, 0, 0, 2),
            (NULL, 3, '隐藏', NULL, 1, 0, 0), (NULL, 1, '技术甲', 'links/a.png', 1, 1, 0),
            (NULL, 2, '生活甲', 'https://example.com/b.png', 1, 1, 5),
            (NULL, 2, '生活乙', 'links/deleted.png', 1, 1, 2),
            (NULL, NULL, '未分组甲', NULL, 1, 1, 0), (NULL, NULL, '未分组乙', NULL, 1, 1, 0);
        """
})
@Sql(statements = "DROP TABLE friend_link, friend_link_group, `user`",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class FriendLinkServiceTest {

    @Autowired
    private FriendLinkService friendLinkService;

    @MockitoBean
    private SiteSettingService siteSettingService;

    @MockitoBean
    private FileRecordService fileRecordService;

    /**
     * 关闭申请和邮箱未验证均拒绝写入，成功时绑定当前用户并等待审核
     */
    @Test
    void shouldRequireOpenApplicationsAndVerifiedEmail() {
        SiteSetting site = new SiteSetting();
        site.setLinkApplyEnabled(0);
        when(siteSettingService.getCurrentSiteSetting()).thenReturn(site);
        FriendLinkApplyDTO application = new FriendLinkApplyDTO();
        application.setName(" 山间 ");
        application.setUrl("https://example.com");
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            BusinessException closed = catchThrowableOfType(BusinessException.class,
                    () -> friendLinkService.applyFriendLink(application));
            site.setLinkApplyEnabled(1);
            BusinessException unverified = catchThrowableOfType(BusinessException.class,
                    () -> friendLinkService.applyFriendLink(application));
            assertThat(closed.getCode()).isEqualTo(403);
            assertThat(unverified.getCode()).isEqualTo(409);

            session.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            Long friendLinkId = friendLinkService.applyFriendLink(application);
            FriendLinkDetailVO detail = friendLinkService.getFriendLinkDetail(friendLinkId);
            assertThat(detail.getName()).isEqualTo("山间");
            assertThat(detail.getStatus()).isZero();
            assertThat(detail.getUserId()).isEqualTo(7L);
            assertThat(detail.getContactEmail()).isEqualTo("a@example.com");
            assertThat(detail.getGroupId()).isNull();
        }
        long count = friendLinkService.count();
        assertThat(count).isEqualTo(9);
    }

    /**
     * 批量审核须整批命中，重复 ID 只处理一次，分组不改变显隐和排序
     */
    @Test
    void shouldRollBackMixedReviewAndApproveDistinctApplications() {
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> friendLinkService.approveFriendLinks(List.of(1L, 3L), 2L));
        BusinessException missingGroup = catchThrowableOfType(BusinessException.class,
                () -> friendLinkService.approveFriendLinks(List.of(1L), 99L));
        assertThat(conflict.getCode()).isEqualTo(409);
        assertThat(missingGroup.getCode()).isEqualTo(404);
        FriendLinkDetailVO pending = friendLinkService.getFriendLinkDetail(1L);
        assertThat(pending.getStatus()).isZero();
        assertThat(pending.getGroupId()).isEqualTo(1L);

        friendLinkService.approveFriendLinks(List.of(1L, 1L, 2L), 2L);
        FriendLinkQueryDTO query = new FriendLinkQueryDTO();
        query.setStatus(1);
        query.setGroupId(2L);
        query.setKeyword("申请");
        PageResult<FriendLinkListVO> page = friendLinkService.getFriendLinkPage(query);
        assertThat(page.getRows()).extracting(FriendLinkListVO::getId, FriendLinkListVO::getIsVisible,
                        FriendLinkListVO::getOrderNum)
                .containsExactly(tuple(2L, 0, 2), tuple(1L, 1, 3));
        FriendLinkDetailVO unverified = friendLinkService.getFriendLinkDetail(2L);
        assertThat(unverified.getContactEmail()).isNull();
    }

    /**
     * 过滤待审、隐藏和空分组，同序按 ID 排列，未分组合并到最后
     */
    @Test
    void shouldGroupPublicLinksAndResolveOnlyRegisteredImages() {
        when(fileRecordService.getImageUrls(List.of("links/deleted.png", "links/a.png")))
                .thenReturn(Map.of("links/a.png", "https://img.example.com/a.png"));
        List<PublicFriendLinkGroupVO> groups = friendLinkService.getPublicFriendLinks();
        assertThat(groups).extracting(PublicFriendLinkGroupVO::getGroupId, PublicFriendLinkGroupVO::getGroupName)
                .containsExactly(tuple(2L, "生活"), tuple(1L, "技术"), tuple(null, "未分组"));
        assertThat(groups.getFirst().getLinks()).extracting(PublicFriendLinkVO::getId, PublicFriendLinkVO::getLogo)
                .containsExactly(tuple(6L, null), tuple(5L, "https://example.com/b.png"));
        assertThat(groups.get(1).getLinks()).extracting(PublicFriendLinkVO::getLogo)
                .containsExactly("https://img.example.com/a.png");
        assertThat(groups.getLast().getLinks()).extracting(PublicFriendLinkVO::getId).containsExactly(7L, 8L);
    }

    /**
     * 后台直接添加免审，编辑可清空可选字段，不能替换为未登记的图片
     */
    @Test
    void shouldValidateNewLogoAndAllowClearingOptionalFields() {
        FriendLinkDTO form = new FriendLinkDTO();
        form.setName("小站");
        form.setUrl("https://example.com");
        form.setDescription("旅行");
        form.setGroupId(1L);
        form.setLogo("links/site.png");
        when(fileRecordService.hasImages(Map.of(UploadEnum.LINK_LOGO, "links/site.png"))).thenReturn(true);
        Long friendLinkId = friendLinkService.addFriendLink(form);
        FriendLinkDetailVO detail = friendLinkService.getFriendLinkDetail(friendLinkId);
        assertThat(detail.getUserId()).isNull();
        assertThat(detail.getStatus()).isOne();
        assertThat(detail.getIsVisible()).isOne();
        assertThat(detail.getOrderNum()).isZero();
        assertThat(detail.getLogo()).isEqualTo("links/site.png");

        form.setLogo("links/missing.png");
        BusinessException invalid = catchThrowableOfType(BusinessException.class,
                () -> friendLinkService.updateFriendLink(friendLinkId, form));
        assertThat(invalid.getCode()).isEqualTo(400);
        form.setLogo(null);
        form.setDescription(null);
        form.setGroupId(null);
        friendLinkService.updateFriendLink(friendLinkId, form);
        FriendLinkDetailVO edited = friendLinkService.getFriendLinkDetail(friendLinkId);
        assertThat(edited.getLogo()).isNull();
        assertThat(edited.getDescription()).isNull();
        assertThat(edited.getGroupId()).isNull();
    }
}
