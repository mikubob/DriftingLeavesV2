package xyz.xuan.server.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import tools.jackson.databind.json.JsonMapper;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.PageViewQueryDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.admin.PageViewVO;
import xyz.xuan.pojo.vo.admin.PendingReviewVO;
import xyz.xuan.pojo.vo.admin.StatisticsVO;
import xyz.xuan.server.mapper.ArticleMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证分站统计、文章隐私和待审范围
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:statistics;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        """
        CREATE TABLE page_view (
            id BIGINT PRIMARY KEY, site VARCHAR, visitor_id BIGINT, user_id BIGINT, article_id BIGINT,
            page_path VARCHAR, referrer_host VARCHAR, country VARCHAR, province VARCHAR, city VARCHAR,
            browser VARCHAR, device_type VARCHAR, view_time TIMESTAMP
        );
        """,
        """
        INSERT INTO page_view (id, site, visitor_id, article_id, page_path, referrer_host, city, view_time) VALUES
            (1, 'BLOG', 10, 1, '/one', NULL, '长沙', '2026-05-01'),
            (2, 'BLOG', 10, 1, '/one', NULL, '长沙', '2026-05-02'),
            (3, 'BLOG', 11, 2, '/two', 'a.com', '武汉', '2026-05-02'),
            (4, 'BLOG', 11, 3, '/three', 'a.com', '武汉', '2026-05-02'),
            (5, 'BLOG', 12, 1, '/one', NULL, NULL, '2026-05-03'),
            (6, 'HOME', 10, NULL, '/', NULL, NULL, '2026-05-01');
        """,
        """
        CREATE TABLE article (id BIGINT PRIMARY KEY, author_id BIGINT, title VARCHAR, visibility INT,
            status INT, trash_time TIMESTAMP, visit_count BIGINT DEFAULT 502);
        """,
        """
        INSERT INTO article (id, author_id, title, visibility, status, trash_time) VALUES (1, 8, '公开', 0, 2, NULL), (2, 7, '本人', 2, 2, NULL),
            (3, 8, '他人', 2, 2, NULL), (4, 8, '待审', 0, 1, NULL), (5, 8, '回收', 0, 1, '2026-05-01');
        """,
        "CREATE TABLE article_comment (status INT, root_id BIGINT)",
        "INSERT INTO article_comment VALUES (0, NULL), (0, 1), (1, NULL)",
        "CREATE TABLE guestbook_message (status INT, root_id BIGINT, is_private INT, user_id BIGINT)",
        "INSERT INTO guestbook_message VALUES (0, NULL, 1, 7), (0, NULL, 1, 8), (0, NULL, 0, 8), (1, 1, NULL, 7)",
        "CREATE TABLE friend_link (status INT)",
        "INSERT INTO friend_link VALUES (1)"
})
@Sql(statements = "DROP TABLE page_view, article, article_comment, guestbook_message, friend_link",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class StatisticsServiceTest {

    @Autowired
    private PageViewService pageViewService;

    @Autowired
    private PendingReviewService pendingReviewService;

    @Autowired
    private ArticleMapper articleMapper;

    @Autowired
    private JsonMapper jsonMapper;

    private StpLogic originalAdmin;
    private StpLogic admin;
    private final PageViewQueryDTO query = new PageViewQueryDTO();

    /**
     * 使用仅能查看本人私密文章的后台账号
     */
    @BeforeEach
    void setUpAdmin() {
        originalAdmin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        admin = mock(StpLogic.class);
        when(admin.getLoginType()).thenReturn(AuthConstants.ADMIN_LOGIN_TYPE);
        when(admin.getLoginIdAsLong()).thenReturn(7L);
        SaManager.putStpLogic(admin);
        query.setSite(SiteEnum.BLOG);
        query.setStartTime(LocalDateTime.of(2026, 5, 1, 0, 0));
        query.setEndTime(query.getStartTime().plusDays(2));
    }

    /**
     * 恢复后台会话
     */
    @AfterEach
    void restoreAdmin() {
        SaManager.putStpLogic(originalAdmin);
    }

    /**
     * 跨天按访客去重，分组各自去重，私密文章计入总量但排行按阅读权限筛选
     */
    @Test
    void shouldCountVisitorsWithinEachGroup() {
        StatisticsVO statistics = pageViewService.getStatistics(query);
        assertThat(statistics.getPv()).isEqualTo(4);
        assertThat(statistics.getUv()).isEqualTo(2);
        assertThat(statistics.getTrend()).extracting(StatisticsVO.Daily::getUv).containsExactly(1L, 2L);
        assertThat(statistics.getRegions()).extracting(StatisticsVO.Region::getUv).containsExactly(1L, 1L);
        assertThat(statistics.getReferrers()).extracting(StatisticsVO.Referrer::getPv).containsExactly(2L, 2L);
        assertThat(statistics.getArticles()).extracting(StatisticsVO.ArticleRank::getArticleId).containsExactly(1L, 2L);
        assertThat(statistics.getArticles().getFirst().getViews()).isEqualTo(2);

        when(admin.hasPermission(AuthConstants.ARTICLE_DETAILS)).thenReturn(true);
        StatisticsVO all = pageViewService.getStatistics(query);
        assertThat(all.getArticles()).extracting(StatisticsVO.ArticleRank::getArticleId).containsExactly(1L, 2L, 3L);

        query.setSite(SiteEnum.CV);
        StatisticsVO empty = pageViewService.getStatistics(query);
        assertThat(empty.getPv()).isZero();
        assertThat(empty.getUv()).isZero();
        assertThat(empty.getTrend()).isEmpty();
        assertThat(empty.getRegions()).isEmpty();
        assertThat(empty.getReferrers()).isEmpty();
        assertThat(empty.getArticles()).isEmpty();
    }

    /**
     * 同时刻按 ID 倒序，筛选和总条数均不透露无权查看的文章关联
     */
    @Test
    void shouldHidePrivateArticleAssociations() {
        query.setVisitorId(11L);
        PageQuery page = new PageQuery();
        PageResult<PageViewVO> views = pageViewService.getPageViewPage(page, query);
        assertThat(views.getRows()).extracting(PageViewVO::getId).containsExactly(4L, 3L);
        assertThat(views.getRows().getFirst().getArticleId()).isNull();
        assertThat(views.getRows().getFirst().getPagePath()).isNull();
        assertThat(views.getRows().getLast().getPagePath()).isEqualTo("/two");

        query.setArticleId(3L);
        PageResult<PageViewVO> hidden = pageViewService.getPageViewPage(page, query);
        assertThat(hidden.getTotal()).isZero();
        when(admin.hasPermission(AuthConstants.ARTICLE_DETAILS)).thenReturn(true);
        PageResult<PageViewVO> visible = pageViewService.getPageViewPage(page, query);
        assertThat(visible.getRows()).extracting(PageViewVO::getPagePath).containsExactly("/three");
    }

    /**
     * 一次清理超过一批的访问，保留截止时刻、其他站点和文章累计阅读量
     */
    @Test
    @Sql(statements = """
            INSERT INTO page_view (id, site, visitor_id, article_id, view_time)
            SELECT x, 'BLOG', 10, 1, '2026-05-01' FROM SYSTEM_RANGE(10, 510);
            """)
    @SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
    void shouldClearOnlyEarlierViewsOfOneSite() {
        pageViewService.clearPageViews(SiteEnum.BLOG, query.getStartTime().plusDays(1));
        StatisticsVO blog = pageViewService.getStatistics(query);
        assertThat(blog.getPv()).isEqualTo(3);
        query.setSite(SiteEnum.HOME);
        StatisticsVO home = pageViewService.getStatistics(query);
        assertThat(home.getPv()).isOne();
        Article article = articleMapper.selectOne(Wrappers.<Article>lambdaQuery()
                .select(Article::getVisitCount)
                .eq(Article::getId, 1L));
        assertThat(article.getVisitCount()).isEqualTo(502);
    }

    /**
     * 无权审核的项目省略，有权审核且无待审记录时保留零值
     */
    @Test
    void shouldCountOnlyReviewableItems() {
        when(admin.getPermissionList()).thenReturn(List.of(AuthConstants.FRIEND_LINK_REVIEW));
        PendingReviewVO links = pendingReviewService.getPendingReviews();
        assertThat(jsonMapper.writeValueAsString(links)).isEqualTo("{\"links\":0}");

        when(admin.getPermissionList()).thenReturn(List.of(AuthConstants.ARTICLE_REVIEW,
                AuthConstants.COMMENT_REVIEW, AuthConstants.GUESTBOOK_REVIEW));
        PendingReviewVO pending = pendingReviewService.getPendingReviews();
        assertThat(pending.getArticles()).isOne();
        assertThat(pending.getComments()).isEqualTo(2);
        assertThat(pending.getMessages()).isEqualTo(2);
        assertThat(pending.getLinks()).isNull();

        when(admin.getPermissionList()).thenReturn(List.of(
                AuthConstants.GUESTBOOK_REVIEW, AuthConstants.GUESTBOOK_DETAILS));
        PendingReviewVO messages = pendingReviewService.getPendingReviews();
        assertThat(messages.getMessages()).isEqualTo(3);
    }
}
