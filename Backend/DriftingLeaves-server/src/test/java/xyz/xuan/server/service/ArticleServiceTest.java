package xyz.xuan.server.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.transaction.support.TransactionTemplate;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.ArticleReviewDTO;
import xyz.xuan.pojo.dto.admin.ArticleUpdateDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleContent;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.mapper.ArticleLikeMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.ArticleTagMapper;
import xyz.xuan.server.mapper.PageViewMapper;
import xyz.xuan.server.mapper.SubscriptionMapper;
import xyz.xuan.server.task.ArticleTrashCleanupTask;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证送审、发布、订阅资格和回收站事务
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:article;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = {
        """
        CREATE TABLE article (
            id BIGINT PRIMARY KEY, author_id BIGINT, category_id BIGINT, title VARCHAR(255), slug VARCHAR(191),
            summary VARCHAR(500), cover VARCHAR(512), article_type INT, original_author VARCHAR(128),
            source_url VARCHAR(2048), status INT, reject_reason VARCHAR(500), visibility INT, is_top INT,
            allow_comment INT, visit_count BIGINT, publish_time TIMESTAMP, first_public_time TIMESTAMP,
            trash_time TIMESTAMP, purge_time TIMESTAMP, create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        "CREATE TABLE article_content (article_id BIGINT PRIMARY KEY, content_md TEXT, content_html TEXT)",
        "CREATE TABLE article_tag (id BIGINT PRIMARY KEY, article_id BIGINT, tag_id BIGINT)",
        "INSERT INTO article (id, author_id, status, is_top, visit_count) VALUES (1, 7, 2, 1, 42), (2, 7, 1, 0, 0)",
        "UPDATE article SET visibility = 0, update_time = '2025-01-01 00:00:00'",
        "INSERT INTO article_content VALUES (1, '已发布', '已发布'), (2, '待审核', '待审核')",
        "INSERT INTO article_tag VALUES (1, 1, 8), (2, 2, 9)",
        "CREATE TABLE article_like (id BIGINT PRIMARY KEY, article_id BIGINT)",
        "CREATE TABLE article_comment (id BIGINT PRIMARY KEY, article_id BIGINT)",
        "CREATE TABLE page_view (id BIGINT PRIMARY KEY, article_id BIGINT)",
        "INSERT INTO article_like VALUES (1, 1)",
        "INSERT INTO article_comment VALUES (1, 1), (2, 2)",
        "INSERT INTO page_view VALUES (1, 1)"
})
@Sql(statements = "DROP TABLE article_tag, article_content, article_like, article_comment, page_view, article",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ArticleServiceTest {

    @Autowired
    private ArticleService articleService;

    @MockitoSpyBean
    private ArticleMapper articleMapper;

    @Autowired
    private ArticleContentMapper articleContentMapper;

    @Autowired
    private ArticleTagMapper articleTagMapper;

    @Autowired
    private ArticleTrashService articleTrashService;

    @Autowired
    private ArticleTrashCleanupTask articleTrashCleanupTask;

    @Autowired
    private ArticleCommentMapper articleCommentMapper;

    @Autowired
    private ArticleLikeMapper articleLikeMapper;

    @Autowired
    private PageViewMapper pageViewMapper;

    @Autowired
    private SubscriptionMapper subscriptionMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private SiteSettingService siteSettingService;

    private StpLogic originalAdmin;

    /**
     * 使用稿件作者的后台会话
     */
    @BeforeEach
    void setUpAuthor() {
        originalAdmin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        StpLogic admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        when(admin.getLoginIdAsLong()).thenReturn(7L);
        SaManager.putStpLogic(admin);
    }

    /**
     * 还原后台会话管理对象
     */
    @AfterEach
    void restoreAdmin() {
        SaManager.putStpLogic(originalAdmin);
    }

    /**
     * 上线稿送审后撤下，保留原有置顶和阅读量，同时保存两份正文并清空标签
     */
    @Test
    void shouldSubmitPublishedArticle() {
        ArticleUpdateDTO articleUpdateDTO = buildSubmission();
        articleService.updateArticle(1L, articleUpdateDTO);

        Article article = articleMapper.selectById(1L);
        ArticleContent content = articleContentMapper.selectById(1L);
        ArticleTag articleTag = articleTagMapper.selectById(1L);
        assertThat(article.getStatus()).isEqualTo(1);
        assertThat(article.getVisitCount()).isEqualTo(42L);
        assertThat(article.getIsTop()).isEqualTo(1);
        assertThat(content.getContentMd()).isEqualTo(articleUpdateDTO.getContentMd());
        assertThat(content.getContentHtml()).contains("<h2>新稿</h2>").doesNotContain("script", "alert");
        assertThat(articleTag).isNull();
    }

    /**
     * 初查为草稿、写入时已待审，条件更新未命中时原正文和标签均保留
     */
    @Test
    void shouldRejectStaleSubmission() {
        Article draft = Article.builder().id(2L).authorId(7L).status(0).build();
        doReturn(draft).when(articleMapper).selectById(2L);
        ArticleUpdateDTO articleUpdateDTO = buildSubmission();
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> articleService.updateArticle(2L, articleUpdateDTO));

        ArticleContent content = articleContentMapper.selectById(2L);
        ArticleTag articleTag = articleTagMapper.selectById(2L);
        assertThat(conflict.getCode()).isEqualTo(409);
        assertThat(content.getContentMd()).isEqualTo("待审核");
        assertThat(content.getContentHtml()).isEqualTo("待审核");
        assertThat(articleTag.getTagId()).isEqualTo(9L);
    }

    /**
     * 构造带有需过滤内容的送审表单
     *
     * @return 清空原标签的文章编辑参数
     */
    private ArticleUpdateDTO buildSubmission() {
        ArticleUpdateDTO articleUpdateDTO = new ArticleUpdateDTO();
        articleUpdateDTO.setTitle("新稿");
        articleUpdateDTO.setSlug("new");
        articleUpdateDTO.setArticleType(1);
        articleUpdateDTO.setVisibility(0);
        articleUpdateDTO.setAllowComment(1);
        articleUpdateDTO.setContentMd("## 新稿\n\n<script>alert(1)</script>");
        articleUpdateDTO.setTagIds(List.of());
        articleUpdateDTO.setSubmit(1);
        return articleUpdateDTO;
    }

    /**
     * 审核发布回滚不通知，提交后通知一次，下架重发保留首次时间
     */
    @Test
    void shouldNotifyOnlyAfterFirstPublicCommit() {
        ArticleReviewDTO review = new ArticleReviewDTO();
        review.setDecision(2);
        transactionTemplate.executeWithoutResult(transaction -> {
            articleService.reviewArticle(2L, review);
            transaction.setRollbackOnly();
        });
        Article pending = articleMapper.selectById(2L);
        assertThat(pending.getStatus()).isEqualTo(1);
        assertThat(pending.getFirstPublicTime()).isNull();
        verifyNoInteractions(emailService);

        transactionTemplate.executeWithoutResult(transaction -> {
            articleService.reviewArticle(2L, review);
            verifyNoInteractions(emailService);
        });
        Article published = articleMapper.selectById(2L);
        assertThat(published.getStatus()).isEqualTo(2);
        assertThat(published.getFirstPublicTime()).isNotNull().isEqualTo(published.getPublishTime());
        assertThat(published.getUpdateTime()).isEqualTo(pending.getUpdateTime());
        articleService.updateArticlePublication(2L, 0);
        articleService.updateArticlePublication(2L, 1);
        Article republished = articleMapper.selectById(2L);
        assertThat(republished.getFirstPublicTime()).isEqualTo(published.getFirstPublicTime());
        verify(emailService).sendArticleNotifications(2L);
    }

    /**
     * 待审稿不可直接发布，驳回后不能重复审核或直接发布
     */
    @Test
    void shouldRejectInvalidTransitions() {
        ArticleReviewDTO review = new ArticleReviewDTO();
        review.setDecision(3);
        review.setRejectReason("  请补充来源  ");
        BusinessException pending = catchThrowableOfType(BusinessException.class,
                () -> articleService.updateArticlePublication(2L, 1));
        articleService.reviewArticle(2L, review);
        BusinessException repeated = catchThrowableOfType(BusinessException.class,
                () -> articleService.reviewArticle(2L, review));
        BusinessException rejected = catchThrowableOfType(BusinessException.class,
                () -> articleService.updateArticlePublication(2L, 1));

        Article article = articleMapper.selectById(2L);
        assertThat(pending.getCode()).isEqualTo(409);
        assertThat(repeated.getCode()).isEqualTo(409);
        assertThat(rejected.getCode()).isEqualTo(409);
        assertThat(article.getStatus()).isEqualTo(3);
        assertThat(article.getRejectReason()).isEqualTo("请补充来源");
        verifyNoInteractions(emailService);
    }

    /**
     * 私密稿先发布，改为公开并重新送审通过后才通知
     */
    @Test
    @Sql(statements = "UPDATE article SET status = 0, visibility = 2 WHERE id = 2")
    void shouldWaitForPublicVisibility() {
        articleService.updateArticlePublication(2L, 1);
        Article published = articleMapper.selectById(2L);
        assertThat(published.getPublishTime()).isNotNull();
        assertThat(published.getFirstPublicTime()).isNull();
        verifyNoInteractions(emailService);

        articleService.updateArticle(2L, buildSubmission());
        ArticleReviewDTO review = new ArticleReviewDTO();
        review.setDecision(2);
        articleService.reviewArticle(2L, review);
        Article visible = articleMapper.selectById(2L);
        assertThat(visible.getPublishTime()).isEqualTo(published.getPublishTime());
        assertThat(visible.getFirstPublicTime()).isNotNull();
        verify(emailService).sendArticleNotifications(2L);
    }

    /**
     * 首次公开当秒订阅可收信，晚订阅、停用、未验证、退订、暂停或关闭偏好均不投递
     */
    @Test
    @Sql(statements = {
            "UPDATE article SET first_public_time = '2025-01-01' WHERE id = 1",
            "CREATE TABLE `user` (id BIGINT PRIMARY KEY, email VARCHAR, email_verified_time TIMESTAMP, status INT)",
            "CREATE TABLE subscription (user_id BIGINT, subscribe_time TIMESTAMP, is_subscribed INT, "
                    + "is_disabled INT, notify_article INT)",
            "INSERT INTO `user` SELECT x, 'test@example.invalid', CURRENT_TIMESTAMP, 1 FROM SYSTEM_RANGE(1, 7)",
            "INSERT INTO subscription SELECT x, '2025-01-01', 1, 0, 1 FROM SYSTEM_RANGE(1, 7)",
            "UPDATE subscription SET subscribe_time = '2025-01-02' WHERE user_id = 2",
            "UPDATE subscription SET is_subscribed = 0 WHERE user_id = 3",
            "UPDATE subscription SET is_disabled = 1 WHERE user_id = 4",
            "UPDATE subscription SET notify_article = 0 WHERE user_id = 5",
            "UPDATE `user` SET email_verified_time = NULL WHERE id = 6",
            "UPDATE `user` SET status = 0 WHERE id = 7"
    })
    @Sql(statements = "DROP TABLE subscription, `user`", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void shouldRecheckArticleBeforeDelivery() {
        List<Long> recipients = subscriptionMapper.selectArticleSubscriberIds(1L, 0L);
        String email = subscriptionMapper.selectArticleNotificationEmail(1L, 1L);
        assertThat(recipients).containsExactly(1L);
        assertThat(email).isEqualTo("test@example.invalid");

        articleService.updateArticlePublication(1L, 0);
        String offlineEmail = subscriptionMapper.selectArticleNotificationEmail(1L, 1L);
        assertThat(offlineEmail).isNull();
    }

    /**
     * 本人权限不能混入他人文章，重复回收沿用旧期限，恢复后按新设置重新计算
     */
    @Test
    @Sql(statements = "UPDATE article SET author_id = 8 WHERE id = 2")
    void shouldCheckOwnershipAndKeepTrashDeadline() {
        BusinessException forbidden = catchThrowableOfType(BusinessException.class,
                () -> articleTrashService.updateArticleTrash(List.of(1L, 2L), 1));
        Article current = articleMapper.selectById(1L);
        assertThat(forbidden.getCode()).isEqualTo(403);
        assertThat(current.getTrashTime()).isNull();

        SiteSetting site = new SiteSetting();
        site.setArticleTrashDays(7);
        when(siteSettingService.getCurrentSiteSetting()).thenReturn(site);
        articleTrashService.updateArticleTrash(List.of(1L, 1L), 1);
        Article trashed = articleMapper.selectById(1L);
        assertThat(trashed.getPurgeTime()).isEqualTo(trashed.getTrashTime().plusDays(7));
        site.setArticleTrashDays(0);
        articleTrashService.updateArticleTrash(List.of(1L), 1);
        Article repeated = articleMapper.selectById(1L);
        assertThat(repeated.getPurgeTime()).isEqualTo(trashed.getPurgeTime());

        articleTrashService.updateArticleTrash(List.of(1L), 0);
        Article restored = articleMapper.selectById(1L);
        assertThat(restored.getStatus()).isZero();
        assertThat(restored.getTrashTime()).isNull();
        assertThat(restored.getPurgeTime()).isNull();
        articleTrashService.updateArticleTrash(List.of(1L), 1);
        Article retained = articleMapper.selectById(1L);
        assertThat(retained.getPurgeTime()).isNull();
    }

    /**
     * 手动删除初查时两篇均已回收，最终仅一篇仍在回收站，所有写入均回滚
     */
    @Test
    @Sql(statements = "UPDATE article SET trash_time = CURRENT_TIMESTAMP WHERE id = 1")
    void shouldRollBackPartialManualPurge() {
        doReturn(2L).when(articleMapper).selectCount(any());
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> articleTrashService.purgeArticles(List.of(1L, 2L)));
        assertThat(conflict.getCode()).isEqualTo(409);
        assertPurgeRolledBack();
    }

    /**
     * 初查后有文章被恢复并按新期限回收，最终删除须排除未到期文章并回滚整批
     */
    @Test
    @Sql(statements = {
            "UPDATE article SET trash_time = '2024-01-01', purge_time = '2024-01-08'",
            "UPDATE article SET purge_time = '2099-01-01' WHERE id = 2"
    })
    void shouldRecheckDeadlineAtFinalDelete() {
        doReturn(List.of(1L, 2L)).when(articleMapper).selectObjs(any());
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                articleTrashService::purgeExpiredArticles);
        assertThat(conflict.getCode()).isEqualTo(409);
        assertPurgeRolledBack();
    }

    /**
     * 核对主表、正文、标签、评论、点赞和访问记录的文章关联
     */
    private void assertPurgeRolledBack() {
        List<Article> articles = articleMapper.selectByIds(List.of(1L, 2L));
        long contents = articleContentMapper.selectCount(null);
        long tags = articleTagMapper.selectCount(null);
        long comments = articleCommentMapper.selectCount(null);
        long likes = articleLikeMapper.selectCount(null);
        long views = pageViewMapper.selectCount(Wrappers.<PageView>lambdaQuery().eq(PageView::getArticleId, 1L));
        assertThat(articles).hasSize(2);
        assertThat(contents).isEqualTo(2);
        assertThat(tags).isEqualTo(2);
        assertThat(comments).isEqualTo(2);
        assertThat(likes).isOne();
        assertThat(views).isOne();
    }

    /**
     * 每批只清理最早到期的 100 篇，任务继续清理余量，保留未到期、无期限文章及访问记录
     */
    @Test
    @Sql(statements = {
            "UPDATE article SET trash_time = '2024-01-01', purge_time = '2024-01-08' WHERE id = 1",
            "UPDATE article SET trash_time = '2024-01-01' WHERE id = 2",
            "INSERT INTO article (id, trash_time, purge_time) SELECT x, '2024-01-02', '2024-01-09' "
                    + "FROM SYSTEM_RANGE(3, 204)",
            "UPDATE article SET purge_time = '2099-01-01' WHERE id = 204"
    })
    void shouldCleanExpiredArticlesInBatches() {
        int deleted = articleTrashService.purgeExpiredArticles();
        Article first = articleMapper.selectById(1L);
        assertThat(deleted).isEqualTo(100);
        assertThat(first).isNull();

        articleTrashCleanupTask.cleanExpiredArticles();
        List<Article> remaining = articleMapper.selectList(null);
        long views = pageViewMapper.selectCount(Wrappers.<PageView>lambdaQuery().isNull(PageView::getArticleId));
        long contents = articleContentMapper.selectCount(null);
        long tags = articleTagMapper.selectCount(null);
        long comments = articleCommentMapper.selectCount(null);
        long likes = articleLikeMapper.selectCount(null);
        assertThat(remaining).extracting(Article::getId).containsExactlyInAnyOrder(2L, 204L);
        assertThat(views).isOne();
        assertThat(contents).isOne();
        assertThat(tags).isOne();
        assertThat(comments).isOne();
        assertThat(likes).isZero();
    }
}
