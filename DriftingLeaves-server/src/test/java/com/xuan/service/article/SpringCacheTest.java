package com.xuan.service.article;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogCategory;
import com.xuan.entity.article.BlogTag;
import com.xuan.mapper.article.CategoryMapper;
import com.xuan.mapper.article.TagMapper;
import com.xuan.vo.article.CategorySortVO;
import com.xuan.vo.article.CategoryVO;
import com.xuan.vo.article.TagVO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 验证分类与标签业务的 Spring Cache 注解及 Redis JSON 序列化器。
 */
@SpringBootTest(properties = {
        "app.database-zone=Asia/Shanghai",
        "spring.cache.type=simple",
        "spring.datasource.url=jdbc:h2:mem:springcache;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
@Transactional
class SpringCacheTest {

    @Autowired
    private ICategoryService categoryService;

    @Autowired
    private ITagService tagService;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private GenericJacksonJsonRedisSerializer redisJsonSerializer;

    @MockitoSpyBean
    private CategoryMapper categoryMapper;

    @MockitoSpyBean
    private TagMapper tagMapper;

    /**
     * 准备分类和标签缓存的测试数据。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeAll
    static void seed(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE blog_tag (tag_id BIGINT AUTO_INCREMENT PRIMARY KEY, tag_name VARCHAR(64), slug VARCHAR(100),
                    create_time TIMESTAMP(3) DEFAULT '2026-10-29 10:00:00.000',
                    update_time TIMESTAMP(3) DEFAULT '2026-10-29 10:01:01.123');
                CREATE TABLE blog_category (category_id BIGINT AUTO_INCREMENT PRIMARY KEY, category_name VARCHAR(64),
                    slug VARCHAR(100), description VARCHAR(255), sort_order INT, status INT,
                    create_time TIMESTAMP(3) DEFAULT '2026-10-29 10:00:00.000',
                    update_time TIMESTAMP(3) DEFAULT '2026-10-29 10:01:01.123');
                CREATE TABLE blog_article(article_id BIGINT PRIMARY KEY, category_id BIGINT);
                CREATE TABLE blog_article_tag(article_id BIGINT, tag_id BIGINT);
                """);
    }

    /**
     * 清空分类和标签缓存，防止前一用例的读取结果影响断言。
     */
    @BeforeEach
    void clearCaches() {
        for (String name : cacheManager.getCacheNames()) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
        clearInvocations(categoryMapper, tagMapper);
    }

    /**
     * 重复查询分类命中缓存，清除后再次读取最新数据。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void cachesAndEvictsCategoryQueries(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, category_name, slug, description, sort_order, status)
                VALUES (1, 'Java', 'java', '后端', 1, 1), (2, 'Go', 'go', '系统', 2, 0)
                """);

        CategoryPageQueryDTO query = CategoryPageQueryDTO.builder().page(1).pageSize(10).build();
        categoryService.pageCategories(query);
        categoryService.pageCategories(query);
        verify(categoryMapper, times(1)).selectPage(any(), any());

        categoryService.getCategoryById(1L);
        categoryService.getCategoryById(1L);
        verify(categoryMapper, times(1)).selectById(1L);

        // 第二次从 Redis 读取时，仍须保留排序项的类型、顺序和隐藏分类。
        List<CategorySortVO> sorted = categoryService.listCategorySortOrder();
        assertThat(sorted).extracting(CategorySortVO::getLabel).containsExactly("Java", "Go");
        assertThat(categoryService.listCategorySortOrder()).containsExactlyElementsOf(sorted);
        verify(categoryMapper, times(1)).selectList(any());

        // 预设联动缓存，验证写操作会一并清空 articleCategories、articleList、blogReport
        cacheManager.getCache("articleList").put("page:1:10", "cached");
        cacheManager.getCache("blogReport").put("summary", "cached");

        CategoryAddDTO addDTO = new CategoryAddDTO();
        addDTO.setCategoryName("Rust");
        addDTO.setSlug("rust");
        addDTO.setSortOrder(3);
        addDTO.setStatus(1);
        CategoryVO created = categoryService.addCategory(addDTO);

        assertThat(cacheManager.getCache("articleCategories").get("vo:detail:1")).isNull();
        assertThat(cacheManager.getCache("articleCategories").get("sortOrder")).isNull();
        assertThat(cacheManager.getCache("articleList").get("page:1:10")).isNull();
        assertThat(cacheManager.getCache("blogReport").get("summary")).isNull();

        // 重新命中缓存后验证更新、状态修改、排序修改、删除均会失效缓存
        categoryService.getCategoryById(created.getCategoryId());
        CategoryDTO updateDTO = new CategoryDTO("系统编程");
        updateDTO.setCategoryName("Rust Lang");
        updateDTO.setSlug("rust-lang");
        updateDTO.setSortOrder(4);
        categoryService.updateCategory(created.getCategoryId(), updateDTO);
        assertThat(cacheManager.getCache("articleCategories").get("vo:detail:" + created.getCategoryId())).isNull();

        categoryService.listCategorySortOrder();
        categoryService.batchUpdateCategoryStatus(List.of(created.getCategoryId()), 0);
        assertThat(cacheManager.getCache("articleCategories").get("sortOrder")).isNull();

        categoryService.listCategorySortOrder();
        categoryService.updateCategoryOrder(List.of(created.getCategoryId(), 2L, 1L));
        assertThat(cacheManager.getCache("articleCategories").get("sortOrder")).isNull();

        categoryService.getCategoryById(created.getCategoryId());
        categoryService.batchDeleteCategories(List.of(created.getCategoryId()));
        assertThat(cacheManager.getCache("articleCategories").get("vo:detail:" + created.getCategoryId())).isNull();
    }

    /**
     * 重复查询标签命中缓存，清除后再次读取最新数据。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void cachesAndEvictsTagQueries(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                INSERT INTO blog_tag(tag_id, tag_name, slug)
                VALUES (1, 'Java', 'java'), (2, 'Spring', 'spring')
                """);

        TagPageQueryDTO query = TagPageQueryDTO.builder().page(1).pageSize(10).build();
        tagService.pageTags(query);
        tagService.pageTags(query);
        verify(tagMapper, times(1)).selectPage(any(), any());

        tagService.getTagById(1L);
        tagService.getTagById(1L);
        verify(tagMapper, times(1)).selectById(1L);

        cacheManager.getCache("blogReport").put("summary", "cached");

        TagDTO addDTO = new TagDTO();
        addDTO.setTagName("Redis");
        addDTO.setSlug("redis");
        TagVO created = tagService.addTag(addDTO);

        assertThat(cacheManager.getCache("articleTags").get("vo:detail:1")).isNull();
        assertThat(cacheManager.getCache("blogReport").get("summary")).isNull();

        tagService.getTagById(created.getTagId());
        TagDTO updateDTO = new TagDTO();
        updateDTO.setTagName("Redis Cache");
        updateDTO.setSlug("redis-cache");
        tagService.updateTag(created.getTagId(), updateDTO);
        assertThat(cacheManager.getCache("articleTags").get("vo:detail:" + created.getTagId())).isNull();

        tagService.getTagById(created.getTagId());
        tagService.batchDeleteTags(List.of(created.getTagId()));
        assertThat(cacheManager.getCache("articleTags").get("vo:detail:" + created.getTagId())).isNull();
    }

    /**
     * 旧版本的缓存保留实体类型，新版本详情和分页应分别加载 VO，并能通过 Redis 正确还原。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void ignoresLegacyEntityEntriesAndRestoresCachedViews(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, category_name, slug, description, sort_order, status)
                VALUES (10, 'Java', 'java', '后端', 1, 1);
                INSERT INTO blog_tag(tag_id, tag_name, slug) VALUES (20, 'Spring', 'spring');
                """);

        // 1. 模拟仍未过期的实体和旧分页，避免新服务读取时发生类型转换错误。
        Cache categories = cacheManager.getCache("articleCategories");
        Cache tags = cacheManager.getCache("articleTags");
        categories.put("detail:10", new BlogCategory());
        categories.put("page:1:10::", new Page<BlogCategory>());
        tags.put("detail:20", new BlogTag());
        tags.put("page:1:10:", new Page<BlogTag>());

        // 2. 分页、详情和排序均使用真实查询结果进行 Redis 序列化往返检查。
        CategoryVO category = categoryService.getCategoryById(10L);
        TagVO tag = tagService.getTagById(20L);
        assertThat(category.getDescription()).isEqualTo("后端");
        assertThat(tag.getTagName()).isEqualTo("Spring");
        assertThat(redisJsonSerializer.deserialize(redisJsonSerializer.serialize(category))).isEqualTo(category);
        assertThat(redisJsonSerializer.deserialize(redisJsonSerializer.serialize(tag))).isEqualTo(tag);

        IPage<CategoryVO> categoryPage = categoryService.pageCategories(
                CategoryPageQueryDTO.builder().page(1).pageSize(10).build());
        IPage<TagVO> tagPage = tagService.pageTags(TagPageQueryDTO.builder().page(1).pageSize(10).build());
        assertThat(categoryPage.getRecords()).containsExactly(category);
        assertThat(tagPage.getRecords()).containsExactly(tag);
        for (IPage<?> page : List.of(categoryPage, tagPage)) {
            Object restored = redisJsonSerializer.deserialize(redisJsonSerializer.serialize(page));
            assertThat(restored).isInstanceOf(Page.class);
            Page<?> restoredPage = (Page<?>) restored;
            assertThat(restoredPage.getTotal()).isEqualTo(1L);
            assertThat(restoredPage.getRecords()).isEqualTo(page.getRecords());
        }

        List<CategorySortVO> sortList = categoryService.listCategorySortOrder();
        Object restoredSortList = redisJsonSerializer.deserialize(redisJsonSerializer.serialize(sortList));
        assertThat(restoredSortList).isEqualTo(sortList);
    }
}
