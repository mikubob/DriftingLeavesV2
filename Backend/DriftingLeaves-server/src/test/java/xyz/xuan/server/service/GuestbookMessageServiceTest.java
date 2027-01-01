package xyz.xuan.server.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.DiscussionContentDTO;
import xyz.xuan.pojo.dto.GuestbookMessageNotification;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.GuestbookMessageQueryDTO;
import xyz.xuan.pojo.dto.blog.GuestbookMessageDTO;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.vo.DiscussionResultVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageDetailVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageListVO;
import xyz.xuan.pojo.vo.blog.DiscussionReplyVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageVO;
import xyz.xuan.server.mapper.GuestbookMessageMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证讨论范围、状态变更与提交后的通知
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:guestbook_message;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE `user` (id BIGINT PRIMARY KEY, nickname VARCHAR, avatar VARCHAR)",
        "INSERT INTO `user` VALUES (7, '作者', 'avatar.png'), (8, '读者', NULL), (9, '访客', NULL)",
        "CREATE TABLE site_setting (id BIGINT PRIMARY KEY, guestbook_enabled INT)",
        "INSERT INTO site_setting VALUES (1, 1)",
        """
        CREATE TABLE guestbook_message (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, root_id BIGINT, reply_id BIGINT,
            content VARCHAR, is_private INT, status INT, create_time TIMESTAMP DEFAULT '2026-05-01', update_time TIMESTAMP
        );
        """,
        """
        INSERT INTO guestbook_message (user_id, root_id, reply_id, content, is_private, status) VALUES
            (8, NULL, NULL, '公开', 0, 1), (8, NULL, NULL, '私密', 1, 1),
            (7, 2, 2, '私密回复', NULL, 1), (9, 2, 3, '下级回复', NULL, 1),
            (7, 2, 2, '同级回复', NULL, 1), (9, NULL, NULL, '待审公开', 0, 0),
            (9, NULL, NULL, '待审私密', 1, 0), (7, 1, 1, '公开回复', NULL, 1),
            (7, 1, 8, '自回复', NULL, 1);
        """
})
@Sql(statements = "DROP TABLE guestbook_message, site_setting, `user`",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class GuestbookMessageServiceTest {

    @Autowired
    private GuestbookMessageService guestbookMessageService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private GuestbookMessageMapper guestbookMessageMapper;

    @MockitoBean
    private SiteSettingService siteSettingService;

    @MockitoBean
    private FileRecordService fileRecordService;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private EmailService emailService;

    private StpLogic originalAdmin;
    private StpLogic admin;
    private SiteSetting site;

    /**
     * 使用后台身份和默认审核开关
     */
    @BeforeEach
    void setUpAdmin() {
        originalAdmin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        when(admin.getLoginIdAsLong()).thenReturn(7L);
        SaManager.putStpLogic(admin);
        site = new SiteSetting();
        site.setGuestbookEnabled(1);
        site.setGuestbookReview(1);
        when(siteSettingService.getCurrentSiteSetting()).thenReturn(site);
    }

    /**
     * 还原后台会话
     */
    @AfterEach
    void restoreAdmin() {
        SaManager.putStpLogic(originalAdmin);
    }

    /**
     * 博客按主留言分页，回复按发表顺序平铺，关闭入口不影响阅读
     */
    @Test
    void shouldLimitThreadsToReader() {
        site.setGuestbookEnabled(0);
        when(fileRecordService.getImageUrls(List.of("avatar.png"))).thenReturn(Map.of("avatar.png", "signed"));
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            PageResult<GuestbookMessageVO> anonymous = guestbookMessageService.getGuestbookMessagePage(new PageQuery());
            assertThat(anonymous.getTotal()).isOne();
            assertThat(anonymous.getRows().getFirst().getId()).isEqualTo(1L);

            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(8L);
            PageResult<GuestbookMessageVO> owner = guestbookMessageService.getGuestbookMessagePage(new PageQuery());
            assertThat(owner.getRows()).extracting(GuestbookMessageVO::getId).containsExactly(2L, 1L);
            List<DiscussionReplyVO> replies = owner.getRows().getFirst().getReplies();
            assertThat(replies).extracting(DiscussionReplyVO::getId).containsExactly(3L, 4L, 5L);
            assertThat(replies.getFirst().getAvatar()).isEqualTo("signed");
            assertThat(owner.getRows().getFirst().getIsPrivate()).isOne();
            assertThat(owner.getRows().getLast().getReplies()).extracting(DiscussionReplyVO::getId)
                    .containsExactly(8L, 9L);

            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(7L);
            PageResult<GuestbookMessageVO> other = guestbookMessageService.getGuestbookMessagePage(new PageQuery());
            assertThat(other.getTotal()).isOne();
            when(permissionService.canReadPrivateGuestbookMessages(7L)).thenReturn(true);
            PageResult<GuestbookMessageVO> manager = guestbookMessageService.getGuestbookMessagePage(new PageQuery());
            assertThat(manager.getTotal()).isEqualTo(2);
        }
    }

    /**
     * 新留言按当前审核开关入库，关闭入口时两端都不能发言
     */
    @Test
    void shouldApplySwitchesToNewMessages() {
        GuestbookMessageDTO message = new GuestbookMessageDTO();
        message.setContent(" 私密提问 ");
        message.setIsPrivate(1);
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            DiscussionResultVO pending = guestbookMessageService.addGuestbookMessage(message);
            assertThat(pending.getStatus()).isZero();
            site.setGuestbookReview(0);
            DiscussionResultVO approved = guestbookMessageService.addGuestbookMessage(message);
            assertThat(approved.getStatus()).isOne();
            GuestbookMessage saved = guestbookMessageMapper.selectById(pending.getId());
            assertThat(saved.getStatus()).isZero();
            assertThat(saved.getIsPrivate()).isOne();
            assertThat(saved.getContent()).isEqualTo("私密提问");
            assertThat(saved.getUserId()).isEqualTo(8L);

            site.setGuestbookEnabled(0);
            BusinessException closed = catchThrowableOfType(BusinessException.class,
                    () -> guestbookMessageService.addGuestbookMessage(message));
            assertThat(closed.getCode()).isEqualTo(403);
            BusinessException replyDenied = catchThrowableOfType(BusinessException.class,
                    () -> guestbookMessageService.replyGuestbookMessage(1L, message));
            assertThat(replyDenied.getCode()).isEqualTo(403);
        }
        verifyNoInteractions(emailService);
    }

    /**
     * 后台按主留言筛选，回复人没有详情权限时也看不到他人的私密讨论
     */
    @Test
    void shouldFilterAdminPageByRoot() {
        GuestbookMessageQueryDTO query = new GuestbookMessageQueryDTO();
        query.setIsPrivate(1);
        PageResult<GuestbookMessageListVO> hidden = guestbookMessageService.getAdminMessagePage(query);
        assertThat(hidden.getTotal()).isZero();
        when(admin.hasPermission(AuthConstants.GUESTBOOK_DETAILS)).thenReturn(true);
        query.setStatus(1);
        PageResult<GuestbookMessageListVO> visible = guestbookMessageService.getAdminMessagePage(query);
        assertThat(visible.getRows()).extracting(GuestbookMessageListVO::getId).containsExactly(5L, 4L, 3L, 2L);
        GuestbookMessageDetailVO detail = guestbookMessageService.getGuestbookMessageDetail(4L);
        assertThat(detail.getReplyId()).isEqualTo(3L);
        assertThat(detail.getContent()).isEqualTo("下级回复");
        assertThat(detail.getIsPrivate()).isNull();
        assertThat(detail.getPrivateThread()).isOne();
        assertThat(detail.getRootContent()).isEqualTo("私密");
        assertThat(detail.getReplyContent()).isEqualTo("私密回复");
    }

    /**
     * 混入不可见、已通过或回复记录时整批回滚，重复 ID 只通过一次
     */
    @Test
    void shouldApproveOnlyPendingVisibleRoots() {
        for (Long invalidId : List.of(7L, 1L, 8L, 99L)) {
            BusinessException conflict = catchThrowableOfType(BusinessException.class,
                    () -> guestbookMessageService.approveGuestbookMessages(List.of(6L, invalidId)));
            assertThat(conflict.getCode()).isEqualTo(409);
            GuestbookMessage pending = guestbookMessageMapper.selectById(6L);
            assertThat(pending.getStatus()).isZero();
        }
        when(admin.hasPermission(AuthConstants.GUESTBOOK_DETAILS)).thenReturn(true);
        guestbookMessageService.approveGuestbookMessages(List.of(6L, 7L, 7L));
        GuestbookMessage approved = guestbookMessageMapper.selectById(7L);
        assertThat(approved.getStatus()).isOne();
        assertThat(approved.getIsPrivate()).isOne();
        verifyNoInteractions(emailService);
    }

    /**
     * 无详情权限时可审核本人私密主留言，未选中的本人记录仍保持待审
     */
    @Test
    void shouldApproveOnlySelectedOwnPrivateMessage() {
        when(admin.getLoginIdAsLong()).thenReturn(9L);
        guestbookMessageService.approveGuestbookMessages(List.of(7L));
        GuestbookMessage approved = guestbookMessageMapper.selectById(7L);
        GuestbookMessage unselected = guestbookMessageMapper.selectById(6L);
        assertThat(approved.getStatus()).isOne();
        assertThat(unselected.getStatus()).isZero();
        verifyNoInteractions(emailService);
    }

    /**
     * 主留言已删除时，私密讨论中的回复按目标失效处理
     */
    @Test
    void shouldRejectReplyWithoutRoot() {
        guestbookMessageMapper.deleteById(2L);
        DiscussionContentDTO reply = new DiscussionContentDTO();
        reply.setContent("管理员回复");
        BusinessException missingRoot = catchThrowableOfType(BusinessException.class,
                () -> guestbookMessageService.replyGuestbookMessage(3L, reply));
        assertThat(missingRoot.getCode()).isEqualTo(404);
        verifyNoInteractions(emailService);
    }

    /**
     * 条件插入未命中时拒绝回复，外层事务回滚也不通知
     */
    @Test
    void shouldNotifyOnlyAfterOneReplyCommits() {
        DiscussionContentDTO reply = new DiscussionContentDTO();
        reply.setContent("管理员回复");
        for (Long targetId : List.of(2L, 3L)) {
            BusinessException denied = catchThrowableOfType(BusinessException.class,
                    () -> guestbookMessageService.replyGuestbookMessage(targetId, reply));
            assertThat(denied.getCode()).isEqualTo(403);
        }
        for (Long targetId : List.of(6L, 7L, 99L)) {
            BusinessException failure = catchThrowableOfType(BusinessException.class,
                    () -> guestbookMessageService.replyGuestbookMessage(targetId, reply));
            assertThat(failure.getCode()).isEqualTo(404);
        }
        when(admin.hasPermission(AuthConstants.GUESTBOOK_DETAILS)).thenReturn(true);
        transactionTemplate.executeWithoutResult(transaction -> {
            guestbookMessageService.replyGuestbookMessage(4L, reply);
            transaction.setRollbackOnly();
        });
        verifyNoInteractions(emailService);
        Long replyId = transactionTemplate.execute(transaction -> {
            Long insertedId = guestbookMessageService.replyGuestbookMessage(4L, reply);
            verifyNoInteractions(emailService);
            return insertedId;
        });
        GuestbookMessage saved = guestbookMessageMapper.selectById(replyId);
        assertThat(saved.getRootId()).isEqualTo(2L);
        assertThat(saved.getReplyId()).isEqualTo(4L);
        assertThat(saved.getIsPrivate()).isNull();
        assertThat(saved.getStatus()).isOne();
        verify(emailService).sendGuestbookReply(replyId);
    }

    /**
     * 私密通知不读取双方正文和昵称，回复本人或直接目标已删除时不生成通知
     */
    @Test
    void shouldRecheckReplyAndParentBeforeDelivery() {
        GuestbookMessageNotification self = guestbookMessageMapper.selectReplyNotification(9L);
        assertThat(self).isNull();
        GuestbookMessageNotification reply = guestbookMessageMapper.selectReplyNotification(4L);
        assertThat(reply.getRecipientId()).isEqualTo(7L);
        assertThat(reply.getRootUserId()).isEqualTo(8L);
        assertThat(reply.getParentContent()).isNull();
        assertThat(reply.getContent()).isNull();
        assertThat(reply.getNickname()).isNull();
        GuestbookMessageNotification publicReply = guestbookMessageMapper.selectReplyNotification(8L);
        assertThat(publicReply.getParentContent()).isEqualTo("公开");
        assertThat(publicReply.getContent()).isEqualTo("公开回复");
        assertThat(publicReply.getNickname()).isEqualTo("作者");
        guestbookMessageMapper.deleteById(3L);
        GuestbookMessageNotification orphan = guestbookMessageMapper.selectReplyNotification(4L);
        assertThat(orphan).isNull();
        guestbookMessageMapper.deleteById(1L);
        GuestbookMessageNotification removed = guestbookMessageMapper.selectReplyNotification(8L);
        assertThat(removed).isNull();
    }

    /**
     * 不可见记录阻止整批删除，删除中间回复保留同级分支
     */
    @Test
    void shouldDeleteOnlyVisibleBranches() {
        BusinessException denied = catchThrowableOfType(BusinessException.class,
                () -> guestbookMessageService.deleteGuestbookMessages(List.of(1L, 3L)));
        assertThat(denied.getCode()).isEqualTo(403);
        when(admin.hasPermission(AuthConstants.GUESTBOOK_DETAILS)).thenReturn(true);
        guestbookMessageService.deleteGuestbookMessages(List.of(3L, 4L, 3L, 99L));
        List<GuestbookMessage> remaining = guestbookMessageMapper.selectList(null);
        assertThat(remaining).extracting(GuestbookMessage::getId).containsExactlyInAnyOrder(1L, 2L, 5L, 6L, 7L, 8L, 9L);
        guestbookMessageService.deleteGuestbookMessages(List.of(1L, 2L));
        List<GuestbookMessage> pending = guestbookMessageMapper.selectList(null);
        assertThat(pending).extracting(GuestbookMessage::getId).containsExactlyInAnyOrder(6L, 7L);
    }
}
