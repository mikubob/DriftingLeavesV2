package xyz.xuan.server.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.ArticleTagMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 在独立内存库验证分类、标签的批量操作和文章关联
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:category_tag;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        "CREATE TABLE category (id BIGINT PRIMARY KEY, category_name VARCHAR(64), slug VARCHAR(128), "
                + "order_num INT DEFAULT 0, is_visible INT DEFAULT 1, create_time TIMESTAMP, update_time TIMESTAMP)",
        "CREATE TABLE tag (id BIGINT PRIMARY KEY, tag_name VARCHAR(64), slug VARCHAR(128), "
                + "order_num INT DEFAULT 0, is_visible INT DEFAULT 1, create_time TIMESTAMP, update_time TIMESTAMP)",
        "CREATE TABLE article (id BIGINT PRIMARY KEY, category_id BIGINT, trash_time TIMESTAMP)",
        "CREATE TABLE article_tag (id BIGINT PRIMARY KEY, article_id BIGINT, tag_id BIGINT)",
        "INSERT INTO category (id, category_name, slug) VALUES (1, '随笔', 'notes'), (2, '技术', 'tech')",
        "INSERT INTO tag (id, tag_name, slug) VALUES (1, '散步', 'walk'), (2, '春天', 'spring')",
        "INSERT INTO article VALUES (1, 1, NULL), (2, 1, CURRENT_TIMESTAMP), (3, 2, NULL)",
        "INSERT INTO article_tag VALUES (1, 1, 1), (2, 2, 1), (3, 2, 2)"
})
@Sql(statements = "DROP TABLE article_tag, article, tag, category",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class CategoryTagServiceTest {

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private TagService tagService;

    @Autowired
    private ArticleMapper articleMapper;

    @Autowired
    private ArticleTagMapper articleTagMapper;

    /**
     * 排序和显隐互不影响，缺少目标时回滚已写入的项
     */
    @Test
    void shouldRollBackIncompleteBatches() {
        OrderItemDTO first = new OrderItemDTO();
        first.setId(1L);
        first.setOrderNum(3);
        OrderItemDTO missing = new OrderItemDTO();
        missing.setId(99L);
        missing.setOrderNum(4);
        categoryService.updateCategoryOrder(List.of(first));
        tagService.updateTagVisibility(List.of(1L, 1L), 0);

        BusinessException categoryError = catchThrowableOfType(BusinessException.class,
                () -> categoryService.updateCategoryVisibility(List.of(1L, 99L), 0));
        BusinessException tagError = catchThrowableOfType(BusinessException.class,
                () -> tagService.updateTagOrder(List.of(first, missing)));
        assertThat(categoryError.getCode()).isEqualTo(404);
        assertThat(tagError.getCode()).isEqualTo(404);

        PageResult<CategoryTagVO> categories = categoryService.getCategoryPage(new CategoryTagQueryDTO());
        assertThat(categories.getRows()).extracting(CategoryTagVO::getId).containsExactly(2L, 1L);
        assertThat(categories.getRows()).extracting(CategoryTagVO::getIsVisible).containsOnly(1);
        CategoryTagQueryDTO tagQueryDTO = new CategoryTagQueryDTO();
        tagQueryDTO.setIsVisible(0);
        PageResult<CategoryTagVO> tags = tagService.getTagPage(tagQueryDTO);
        assertThat(tags.getRows()).extracting(CategoryTagVO::getOrderNum).containsExactly(0);
    }

    /**
     * 删除时解除普通文章和回收站文章的关联，保留文章及其他分类和标签
     */
    @Test
    void shouldKeepArticlesAndUnrelatedLinks() {
        CategoryTagVO category = categoryService.getCategoryDetail(1L);
        CategoryTagVO tag = tagService.getTagDetail(1L);
        assertThat(category.getArticleCount()).isEqualTo(2L);
        assertThat(tag.getArticleCount()).isEqualTo(2L);

        categoryService.deleteCategories(List.of(1L, 1L, 99L));
        tagService.deleteTags(List.of(1L, 1L, 99L));

        PageResult<CategoryTagVO> categories = categoryService.getCategoryPage(new CategoryTagQueryDTO());
        PageResult<CategoryTagVO> tags = tagService.getTagPage(new CategoryTagQueryDTO());
        assertThat(categories.getRows()).extracting(CategoryTagVO::getId).containsExactly(2L);
        assertThat(tags.getRows()).extracting(CategoryTagVO::getId).containsExactly(2L);

        List<Article> articles = articleMapper.selectList(Wrappers.<Article>lambdaQuery()
                .select(Article::getId, Article::getCategoryId)
                .orderByAsc(Article::getId));
        assertThat(articles).extracting(Article::getId).containsExactly(1L, 2L, 3L);
        assertThat(articles).extracting(Article::getCategoryId).containsExactly(null, null, 2L);
        List<ArticleTag> articleTags = articleTagMapper.selectList(null);
        assertThat(articleTags).extracting(ArticleTag::getArticleId).containsExactly(2L);
        assertThat(articleTags).extracting(ArticleTag::getTagId).containsExactly(2L);
    }
}
