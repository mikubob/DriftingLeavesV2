package xyz.xuan.server.service;

import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.dto.blog.ArticleArchiveQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleQueryDTO;
import xyz.xuan.pojo.entity.ArticleLike;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.ArticleOptionVO;
import xyz.xuan.pojo.vo.blog.ArticleArchiveVO;
import xyz.xuan.pojo.vo.blog.ArticleCardVO;
import xyz.xuan.pojo.vo.blog.ArticleDetailVO;
import xyz.xuan.pojo.vo.blog.ArticleLinkVO;
import xyz.xuan.pojo.vo.blog.ArticleNavigationVO;
import xyz.xuan.server.mapper.ArticleLikeMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证博客文章的阅读范围、访问计数和点赞
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:article_read;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE `user` (id BIGINT PRIMARY KEY, nickname VARCHAR, avatar VARCHAR)",
        "CREATE TABLE site_setting (id BIGINT PRIMARY KEY, comment_enabled INT)",
        "CREATE TABLE category (id BIGINT PRIMARY KEY, category_name VARCHAR, slug VARCHAR, is_visible INT, order_num INT)",
        "CREATE TABLE tag (id BIGINT PRIMARY KEY, tag_name VARCHAR, slug VARCHAR, is_visible INT, order_num INT)",
        """
        CREATE TABLE article (
            id BIGINT PRIMARY KEY, author_id BIGINT DEFAULT 7, title VARCHAR, slug VARCHAR, summary VARCHAR,
            cover VARCHAR, category_id BIGINT DEFAULT 1, status INT DEFAULT 2, visibility INT, is_top INT DEFAULT 0,
            publish_time TIMESTAMP DEFAULT '2026-05-01', trash_time TIMESTAMP, visit_count BIGINT DEFAULT 10,
            article_type INT, original_author VARCHAR, source_url VARCHAR, allow_comment INT DEFAULT 1
        );
        """,
        "CREATE TABLE article_content (article_id BIGINT PRIMARY KEY, content_html TEXT)",
        "CREATE TABLE article_tag (id BIGINT PRIMARY KEY, article_id BIGINT, tag_id BIGINT)",
        "CREATE TABLE article_like (id BIGINT AUTO_INCREMENT PRIMARY KEY, article_id BIGINT, user_id BIGINT, "
                + "create_time TIMESTAMP, UNIQUE (article_id, user_id))",
        "INSERT INTO `user` VALUES (7, '作者', NULL)",
        "INSERT INTO site_setting VALUES (1, 0)",
        "INSERT INTO category VALUES (1, '随笔', 'notes', 1, 1), (2, '隐藏', 'hidden', 0, 2)",
        "INSERT INTO tag VALUES (1, '春天', 'spring', 1, 1), (2, '隐藏', 'hidden', 0, 2)",
        """
        INSERT INTO article (id, title, slug, visibility) VALUES
            (1, '旧文', 'old', 0), (2, '私密', 'private', 2), (3, '春日', 'spring', 0),
            (4, '登录可见', 'login', 1), (5, '新文', 'new', 0), (6, '已回收', 'trash', 0),
            (7, '已下架', 'offline', 0);
        """,
        "UPDATE article SET is_top = 1, publish_time = '2026-04-30 23:59:59' WHERE id = 1",
        "UPDATE article SET category_id = 2 WHERE id = 5",
        "UPDATE article SET trash_time = CURRENT_TIMESTAMP WHERE id = 6",
        "UPDATE article SET status = 4 WHERE id = 7",
        "INSERT INTO article_tag VALUES (1,1,1), (2,2,1), (3,3,1), (4,3,2), (5,5,2), (6,6,1), (7,7,1)",
        "INSERT INTO article_content VALUES (3, '<p>春日</p><img src=\"articles/content/spring.png\">')",
        "INSERT INTO article_like (article_id, user_id, create_time) VALUES (3, 7, '2026-05-01'), (3, 8, '2026-05-02')"
})
@Sql(statements = "DROP TABLE article_like, article_tag, article_content, article, tag, category, site_setting, `user`",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ArticleReadServiceTest {

    private static final String VISITOR_KEY = "4a79c217-462a-43b4-85ef-7eb97e059938";

    @Autowired
    private ArticleReadService articleReadService;

    @Autowired
    private ArticleLikeService articleLikeService;

    @Autowired
    private ArticleLikeMapper articleLikeMapper;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private PageViewService pageViewService;

    @MockitoBean
    private FileRecordService fileRecordService;

    /**
     * 游客列表按置顶排序，归档仅按时间排序，导航和筛选均排除隐藏关联
     */
    @Test
    void shouldLimitAllPublicQueriesToReadableArticles() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(null);
            ArticleQueryDTO query = new ArticleQueryDTO();
            PageResult<ArticleCardVO> page = articleReadService.getArticlePage(query);
            assertThat(page.getRows()).extracting(ArticleCardVO::getId).containsExactly(1L, 5L, 3L);
            assertThat(page.getRows().get(1).getCategory()).isNull();
            ArticleCardVO card = page.getRows().getLast();
            assertThat(card.getTags()).extracting(ArticleOptionVO::getId).containsExactly(1L);
            assertThat(card.getLikeCount()).isEqualTo(2L);
            assertThat(card.getLiked()).isZero();

            query.setTagSlug("hidden");
            PageResult<ArticleCardVO> hidden = articleReadService.getArticlePage(query);
            assertThat(hidden.getTotal()).isZero();
            ArticleArchiveQueryDTO archiveQuery = new ArticleArchiveQueryDTO();
            archiveQuery.setMonth("2026-05");
            PageResult<ArticleArchiveVO> archive = articleReadService.getArchivePage(archiveQuery);
            assertThat(archive.getRows()).extracting(ArticleArchiveVO::getId).containsExactly(5L, 3L);

            List<ArticleNavigationVO> categories = articleReadService.getCategoryNavigation();
            List<ArticleNavigationVO> tags = articleReadService.getTagNavigation();
            assertThat(categories).extracting(ArticleNavigationVO::getArticleCount).containsExactly(2L);
            assertThat(tags).extracting(ArticleNavigationVO::getArticleCount).containsExactly(2L);
            verifyNoInteractions(pageViewService);
        }
    }

    /**
     * 同秒发布时按 ID 取上下篇，共享隐藏标签不产生推荐，分类和标签同时命中只推荐一次
     */
    @Test
    void shouldRecordOneReadAndResolveImages() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(8L);
            String key = "articles/content/spring.png";
            String url = "https://images.example.org/spring.png";
            when(fileRecordService.getImageUrls(List.of(key))).thenReturn(Map.of(key, url));
            ArticleDetailVO article = articleReadService.readArticle("spring", VISITOR_KEY, "search.example.org");
            assertThat(article.getVisitCount()).isEqualTo(11L);
            assertThat(article.getLiked()).isOne();
            assertThat(article.getAllowComment()).isZero();
            assertThat(article.getContentHtml()).contains(url).doesNotContain(key);
            assertThat(article.getPrevious().getId()).isEqualTo(1L);
            assertThat(article.getNext().getId()).isEqualTo(4L);
            assertThat(article.getRelated()).extracting(ArticleLinkVO::getId).containsExactly(4L, 1L);

            ArgumentCaptor<PageViewDTO> pageView = ArgumentCaptor.forClass(PageViewDTO.class);
            verify(pageViewService).recordPageView(pageView.capture(), eq(3L));
            assertThat(pageView.getValue().getSite()).isEqualTo(SiteEnum.BLOG);
            assertThat(pageView.getValue().getPagePath()).isEqualTo("/articles/spring");
            assertThat(pageView.getValue().getVisitorKey()).isEqualTo(VISITOR_KEY);
            assertThat(pageView.getValue().getReferrerHost()).isEqualTo("search.example.org");
        }
    }

    /**
     * 访问写入失败回滚阅读量，不可读的文章不调用访问服务
     */
    @Test
    void shouldNotCountFailedReads() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(null);
            for (String slug : List.of("private", "login", "trash", "offline")) {
                BusinessException denied = catchThrowableOfType(BusinessException.class,
                        () -> articleReadService.readArticle(slug, VISITOR_KEY, null));
                assertThat(denied.getCode()).isEqualTo(404);
            }
            verifyNoInteractions(pageViewService);
            doThrow(new BusinessException(500, "访问记录保存失败")).when(pageViewService).recordPageView(any(), eq(3L));
            BusinessException failure = catchThrowableOfType(BusinessException.class,
                    () -> articleReadService.readArticle("spring", VISITOR_KEY, null));
            PageResult<ArticleCardVO> page = articleReadService.getArticlePage(new ArticleQueryDTO());
            assertThat(failure.getCode()).isEqualTo(500);
            assertThat(page.getRows()).extracting(ArticleCardVO::getVisitCount).containsOnly(10L);
        }
    }

    /**
     * 作者可读本人私密稿，其他账号须同时具备两项权限，点赞和取消沿用相同条件
     */
    @Test
    void shouldRequireBothPermissionsForPrivateArticles() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(7L);
            articleReadService.checkArticleReadable(2L);
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(8L);
            session.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            when(permissionService.getPermissionKeysByUserId(8L)).thenReturn(List.of(AuthConstants.ADMIN_ACCESS));
            BusinessException denied = catchThrowableOfType(BusinessException.class,
                    () -> articleLikeService.likeArticle(2L));
            assertThat(denied.getCode()).isEqualTo(404);

            when(permissionService.getPermissionKeysByUserId(8L))
                    .thenReturn(List.of(AuthConstants.ADMIN_ACCESS, AuthConstants.ARTICLE_DETAILS));
            articleLikeService.likeArticle(2L);
            when(permissionService.getPermissionKeysByUserId(8L)).thenReturn(List.of(AuthConstants.ARTICLE_DETAILS));
            BusinessException revoked = catchThrowableOfType(BusinessException.class,
                    () -> articleLikeService.unlikeArticle(2L));
            assertThat(revoked.getCode()).isEqualTo(404);
            verifyNoInteractions(pageViewService);
        }
    }

    /**
     * 重复点赞保留原时间，重复取消只移除本人的赞
     */
    @Test
    void shouldKeepLikesIdempotent() {
        try (MockedStatic<StpUtil> session = mockStatic(StpUtil.class)) {
            session.when(StpUtil::getLoginIdDefaultNull).thenReturn(8L);
            session.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            ArticleLike original = articleLikeMapper.selectById(2L);
            articleLikeService.likeArticle(3L);
            ArticleLike repeated = articleLikeMapper.selectById(2L);
            assertThat(repeated).isEqualTo(original);

            articleLikeService.unlikeArticle(3L);
            articleLikeService.unlikeArticle(3L);
            List<ArticleLike> remaining = articleLikeMapper.selectList(null);
            assertThat(remaining).extracting(ArticleLike::getUserId).containsExactly(7L);
            verifyNoInteractions(pageViewService);
        }
    }
}
