package xyz.xuan.server.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.ArticleUpdateDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleContent;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.server.mapper.ArticleContentMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.ArticleTagMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证编辑送审的写入条件和关联数据
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:article;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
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
        "INSERT INTO article_content VALUES (1, '已发布', '已发布'), (2, '待审核', '待审核')",
        "INSERT INTO article_tag VALUES (1, 1, 8), (2, 2, 9)"
})
@Sql(statements = "DROP TABLE article_tag, article_content, article",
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
}
