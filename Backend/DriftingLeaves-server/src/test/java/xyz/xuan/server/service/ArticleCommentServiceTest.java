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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.ArticleCommentNotification;
import xyz.xuan.pojo.dto.DiscussionContentDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.ArticleCommentQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleCommentDTO;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.vo.DiscussionResultVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentListVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentProgressVO;
import xyz.xuan.pojo.vo.blog.DiscussionReplyVO;
import xyz.xuan.pojo.vo.blog.DiscussionVO;
import xyz.xuan.server.mapper.ArticleCommentMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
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
        "spring.datasource.url=jdbc:h2:mem:article_comment;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE `user` (id BIGINT PRIMARY KEY, nickname VARCHAR, avatar VARCHAR)",
        "INSERT INTO `user` VALUES (7, '作者', 'avatar.png'), (8, '读者', NULL), (9, '访客', NULL)",
        """
        CREATE TABLE article (
            id BIGINT PRIMARY KEY, author_id BIGINT, title VARCHAR, slug VARCHAR, visibility INT DEFAULT 0,
            status INT DEFAULT 2, trash_time TIMESTAMP, allow_comment INT DEFAULT 1
        );
        """,
        "INSERT INTO article (id, author_id, title) VALUES (1, 7, '随笔'), (2, 8, '游记')",
        """
        CREATE TABLE article_comment (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, article_id BIGINT, user_id BIGINT, root_id BIGINT, reply_id BIGINT,
            content VARCHAR, status INT, create_time TIMESTAMP DEFAULT '2026-05-01', update_time TIMESTAMP
        );
        """,
        """
        INSERT INTO article_comment (article_id, user_id, root_id, reply_id, content, status) VALUES
            (1, 8, NULL, NULL, '主评论', 1), (1, 7, 1, 1, '作者回复', 1), (1, 9, 1, 2, '追问', 1),
            (1, 7, 1, 3, '待审回复', 0), (1, 7, NULL, NULL, '待审主评论', 0),
            (2, 7, NULL, NULL, '他人文章', 1), (1, 8, 1, 1, '自回复', 1);
        """
})
@Sql(statements = "DROP TABLE article_comment, article, `user`", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ArticleCommentServiceTest {

    @Autowired
    private ArticleCommentService articleCommentService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoSpyBean
    private ArticleCommentMapper articleCommentMapper;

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
     * 使用作者身份和默认审核开关
     */
    @BeforeEach
    void setUpAuthor() {
        originalAdmin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        when(admin.getLoginIdAsLong()).thenReturn(7L);
        SaManager.putStpLogic(admin);
        site = new SiteSetting();
        site.setCommentEnabled(1);
        site.setCommentReview(1);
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
     * 只分页主评论，回复按时间和 ID 平铺，已通过的讨论不受关闭发言影响
     */
    @Test
    void shouldListApprovedThreads() {
        site.setCommentEnabled(0);
        when(fileRecordService.getImageUrls(List.of("avatar.png"))).thenReturn(Map.of("avatar.png", "signed"));
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(null);
            PageResult<DiscussionVO> page = articleCommentService.getArticleCommentPage(1L, new PageQuery());
            assertThat(page.getTotal()).isOne();
            List<DiscussionReplyVO> replies = page.getRows().getFirst().getReplies();
            assertThat(replies).extracting(DiscussionReplyVO::getId).containsExactly(2L, 3L, 7L);
            assertThat(replies.getFirst().getAvatar()).isEqualTo("signed");
            assertThat(replies.get(1).getReplyId()).isEqualTo(2L);
        }
        when(admin.hasPermission(AuthConstants.COMMENT_REPLY)).thenReturn(true);
        BusinessException closed = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.replyArticleComment(1L, buildReply()));
        assertThat(closed.getCode()).isEqualTo(403);
        verifyNoInteractions(emailService);
    }

    /**
     * 没有回复时保留空列表，未登记的头像不返回对象键
     */
    @Test
    void shouldKeepEmptyRepliesAndHideMissingAvatar() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(null);
            PageResult<DiscussionVO> comments = articleCommentService.getArticleCommentPage(2L, new PageQuery());
            DiscussionVO root = comments.getRows().getFirst();
            assertThat(root.getReplies()).isEmpty();
            assertThat(root.getAvatar()).isNull();
            verify(fileRecordService).getImageUrls(List.of("avatar.png"));
        }
    }

    /**
     * 博客发言不使用后台免审权限，只能回复同篇文章下已通过的目标
     */
    @Test
    void shouldCheckBlogReplyTargetAndReviewSwitch() {
        when(admin.hasPermission(AuthConstants.COMMENT_REPLY)).thenReturn(true);
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            ArticleCommentDTO comment = new ArticleCommentDTO();
            comment.setContent("  回复正文  ");
            for (Long targetId : List.of(4L, 6L, 99L)) {
                comment.setReplyId(targetId);
                BusinessException denied = catchThrowableOfType(BusinessException.class,
                        () -> articleCommentService.addArticleComment(1L, comment));
                assertThat(denied.getCode()).isEqualTo(404);
            }
            comment.setReplyId(3L);
            DiscussionResultVO pending = articleCommentService.addArticleComment(1L, comment);
            assertThat(pending.getStatus()).isZero();
            verifyNoInteractions(emailService);

            site.setCommentReview(0);
            DiscussionResultVO approved = articleCommentService.addArticleComment(1L, comment);
            ArticleComment saved = articleCommentMapper.selectById(approved.getId());
            assertThat(saved.getStatus()).isOne();
            assertThat(saved.getContent()).isEqualTo("回复正文");
            assertThat(saved.getRootId()).isEqualTo(1L);
            verify(emailService).sendArticleCommentReplies(List.of(approved.getId()));
        }
    }

    /**
     * 合并重叠分支并删除待审下级，主评论和同级分支不受影响
     */
    @Test
    void shouldDeleteOnlySelectedBranches() {
        articleCommentService.deleteArticleComments(List.of(2L, 3L, 2L));
        List<ArticleComment> remaining = articleCommentMapper.selectList(null);
        assertThat(remaining).extracting(ArticleComment::getId).containsExactlyInAnyOrder(1L, 5L, 6L, 7L);
        verifyNoInteractions(emailService);
    }

    /**
     * 后台回复详情包含当前发言、所属文章和两级上下文
     */
    @Test
    void shouldReadCommentWithContext() {
        ArticleCommentDetailVO detail = articleCommentService.getArticleCommentDetail(3L);
        assertThat(detail.getArticleTitle()).isEqualTo("随笔");
        assertThat(detail.getNickname()).isEqualTo("访客");
        assertThat(detail.getContent()).isEqualTo("追问");
        assertThat(detail.getRootContent()).isEqualTo("主评论");
        assertThat(detail.getReplyContent()).isEqualTo("作者回复");
    }

    /**
     * 作者列表不含待审内容，进度仅含自己在本人文章下的回复
     */
    @Test
    void shouldLimitAuthorQueries() {
        ArticleCommentQueryDTO query = new ArticleCommentQueryDTO();
        PageResult<ArticleCommentListVO> comments = articleCommentService.getAdminCommentPage(query);
        assertThat(comments.getRows()).extracting(ArticleCommentListVO::getId).containsExactly(7L, 3L, 2L, 1L);
        PageResult<ArticleCommentProgressVO> progress = articleCommentService.getMyReplyPage(1L, new PageQuery());
        assertThat(progress.getRows()).extracting(ArticleCommentProgressVO::getId).containsExactly(4L, 2L);
        BusinessException denied = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.getMyReplyPage(2L, new PageQuery()));
        assertThat(denied.getCode()).isEqualTo(403);
        query.setStatus(0);
        BusinessException forbidden = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.getAdminCommentPage(query));
        assertThat(forbidden.getCode()).isEqualTo(403);
    }

    /**
     * 重复 ID 仅通过一次，混入已处理记录整批回滚，主评论不触发邮件
     */
    @Test
    void shouldApproveOnlyPendingCommentsOnce() {
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.approveArticleComments(List.of(4L, 2L)));
        assertThat(conflict.getCode()).isEqualTo(409);
        ArticleComment pending = articleCommentMapper.selectById(4L);
        assertThat(pending.getStatus()).isZero();
        verifyNoInteractions(emailService);

        transactionTemplate.executeWithoutResult(transaction -> {
            articleCommentService.approveArticleComments(List.of(4L, 5L, 4L));
            verifyNoInteractions(emailService);
        });
        BusinessException repeated = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.approveArticleComments(List.of(4L)));
        assertThat(repeated.getCode()).isEqualTo(409);
        verify(emailService).sendArticleCommentReplies(List.of(4L));
    }

    /**
     * 待审、自回复和删除直接目标后的回复不生成邮件资料
     */
    @Test
    void shouldNotifyOnlyVisibleDirectParent() {
        ArticleCommentNotification pending = articleCommentMapper.selectReplyNotification(4L);
        ArticleCommentNotification self = articleCommentMapper.selectReplyNotification(7L);
        ArticleCommentNotification reply = articleCommentMapper.selectReplyNotification(3L);
        assertThat(pending).isNull();
        assertThat(self).isNull();
        assertThat(reply.getRecipientId()).isEqualTo(7L);
        assertThat(reply.getParentContent()).isEqualTo("作者回复");
        assertThat(reply.getUserId()).isEqualTo(9L);
        assertThat(reply.getContent()).isEqualTo("追问");
        assertThat(reply.getNickname()).isEqualTo("访客");
        assertThat(reply.getCreateTime()).isNotNull();
        articleCommentMapper.deleteById(2L);
        ArticleCommentNotification orphan = articleCommentMapper.selectReplyNotification(3L);
        assertThat(orphan).isNull();
    }

    /**
     * 免审回复由服务端推导主评论，外层事务回滚时不通知
     */
    @Test
    void shouldWaitForReplyCommit() {
        when(admin.hasPermission(AuthConstants.COMMENT_REPLY)).thenReturn(true);
        transactionTemplate.executeWithoutResult(transaction -> {
            DiscussionResultVO reply = articleCommentService.replyArticleComment(3L, buildReply());
            ArticleComment saved = articleCommentMapper.selectById(reply.getId());
            assertThat(saved.getRootId()).isEqualTo(1L);
            assertThat(saved.getStatus()).isOne();
            transaction.setRollbackOnly();
        });
        verifyNoInteractions(emailService);
        DiscussionResultVO reply = articleCommentService.replyArticleComment(3L, buildReply());
        verify(emailService).sendArticleCommentReplies(List.of(reply.getId()));
    }

    /**
     * 免审回复未写入时返回错误，不登记通知
     */
    @Test
    void shouldRejectEmptyInsert() {
        site.setCommentReview(0);
        doReturn(0).when(articleCommentMapper).insert(any(ArticleComment.class));
        BusinessException failure = catchThrowableOfType(BusinessException.class,
                () -> articleCommentService.replyArticleComment(3L, buildReply()));
        assertThat(failure.getCode()).isEqualTo(500);
        verifyNoInteractions(emailService);
    }

    /**
     * 构造合法回复
     *
     * @return 回复表单
     */
    private DiscussionContentDTO buildReply() {
        DiscussionContentDTO reply = new DiscussionContentDTO();
        reply.setContent("沿河两公里");
        return reply;
    }
}
