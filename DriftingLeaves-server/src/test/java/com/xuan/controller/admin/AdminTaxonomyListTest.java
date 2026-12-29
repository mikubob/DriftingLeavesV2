package com.xuan.controller.admin;

import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import cn.dev33.satoken.stp.StpUtil;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.handler.DecimalIdBinder;
import com.xuan.handler.GlobalExceptionHandler;
import com.xuan.mapper.system.OperationLogMapper;
import com.xuan.service.stats.IVisitorService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证后台分类和标签的查询、编辑、关联保护及操作审计。
 */
@SpringBootTest(properties = {
        "app.database-zone=Asia/Shanghai",
        "spring.cache.type=none",
        "spring.datasource.url=jdbc:h2:mem:tagpage;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
@Transactional
class AdminTaxonomyListTest {

    private static final String TAGS = "/admin/tags";
    private static final String CATEGORIES = "/admin/categories";
    private static final AtomicLong USER_IDS = new AtomicLong(100);
    private final long userId = USER_IDS.incrementAndGet();
    private MockMvc mvc;

    // 匿名访问仍由 Sa-Token 拒绝，独立运行本类时不连接外部 Redis。
    @MockitoBean
    private IVisitorService visitorService;

    @MockitoSpyBean
    private OperationLogMapper operationLogMapper;

    /**
     * 准备分类、标签、文章关联和审计测试所需的数据表。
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
                CREATE UNIQUE INDEX uk_tag_name ON blog_tag(tag_name);
                CREATE UNIQUE INDEX uk_category_slug ON blog_category(slug);
                CREATE TABLE blog_article(article_id BIGINT PRIMARY KEY, category_id BIGINT);
                CREATE TABLE blog_article_tag(article_id BIGINT, tag_id BIGINT);
                CREATE TABLE sys_user(user_id BIGINT PRIMARY KEY);
                CREATE TABLE sys_operation_log(
                    log_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, operation_type VARCHAR(32),
                    operation_target VARCHAR(100), target_id BIGINT, permission_code VARCHAR(100),
                    operation_data VARCHAR(10000), result INT, error_message VARCHAR(500),
                    ip_address VARCHAR(45), operation_time TIMESTAMP(3));
                """);
    }

    /**
     * 在测试事务开始前写入模拟登录账号，异步审计的独立事务才能核对操作者。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeTransaction
    void prepareOperator(@Autowired JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO sys_user(user_id) VALUES(?)", userId);
    }

    /**
     * 注册分类和标签控制器，复用应用的 ID 绑定、异常处理和 JSON 转换规则。
     *
     * @param adminTagController 后台标签控制器
     * @param adminCategoryController 后台分类控制器
     * @param decimalIdBinder 路径和查询参数的 ID 绑定器
     * @param globalExceptionHandler 统一异常处理器
     * @param mapper 应用使用的 JSON 映射器
     */
    @BeforeEach
    void setup(@Autowired AdminTagController adminTagController,
               @Autowired AdminCategoryController adminCategoryController,
               @Autowired DecimalIdBinder decimalIdBinder,
               @Autowired GlobalExceptionHandler globalExceptionHandler,
               @Autowired JsonMapper mapper) {
        mvc = MockMvcBuilders.standaloneSetup(adminTagController, adminCategoryController)
                .addFilters((jakarta.servlet.Filter) (request, response, chain) -> {
                    try (MockedStatic<StpUtil> login = mockStatic(StpUtil.class)) {
                        login.when(StpUtil::getLoginIdAsLong).thenReturn(userId);
                        chain.doFilter(request, response);
                    }
                })
                .setMessageConverters(new JacksonJsonHttpMessageConverter(mapper))
                .setControllerAdvice(decimalIdBinder, globalExceptionHandler).build();
    }

    /**
     * 核对日期和时间的序列化格式，保证接口使用统一的本地时间。
     *
     * @param mapper 应用使用的 JSON 映射器
     */
    @Test
    void usesLocalTimeFormats(@Autowired JsonMapper mapper) {
        String json = "\"2026-10-29 00:01\"";
        LocalDateTime local = LocalDateTime.of(2026, 10, 29, 0, 1);
        assertEquals(local, mapper.readValue(json, LocalDateTime.class));
        assertEquals(json, mapper.writeValueAsString(local.plusSeconds(59).plusNanos(123_000_000)));
        assertEquals("\"2026-10-29\"", mapper.writeValueAsString(local.toLocalDate()));
        assertEquals("\"00:01:00\"", mapper.writeValueAsString(local.toLocalTime()));
        assertEquals(local.toLocalDate(), mapper.readValue("\"2026-10-29\"", LocalDate.class));
        assertEquals(local.toLocalTime(), mapper.readValue("\"00:01:00\"", LocalTime.class));
    }

    /**
     * 匿名访问后台分类和标签时应被拒绝。
     *
     * @param context 测试应用上下文
     */
    @Test
    void requiresLogin(@Autowired WebApplicationContext context) throws Exception {
        MockMvc securedMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new SaTokenContextFilterForJakartaServlet()).build();
        securedMvc.perform(get("/api" + TAGS).contextPath("/api")).andExpect(status().isUnauthorized());
        securedMvc.perform(get("/api" + CATEGORIES).contextPath("/api")).andExpect(status().isUnauthorized());
    }

    /**
     * 没有匹配记录时返回空列表和正确的分页信息。
     */
    @Test
    void returnsEmptyPages() throws Exception {
        for (String path : new String[]{TAGS, CATEGORIES}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value("0"))
                    .andExpect(jsonPath("$.data.totalPages").value("0"))
                    .andExpect(jsonPath("$.data.records").isArray())
                    .andExpect(jsonPath("$.data.records").isEmpty());
        }
    }

    /**
     * 分页查询标签时按主键稳定排序，避免翻页重复。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void pagesTagsInIdOrder(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_tag(tag_id, tag_name, slug)
                SELECT X, CONCAT('Java', X), CONCAT('java-', X) FROM SYSTEM_RANGE(101, 1, -1)
                """);
        mvc.perform(get(TAGS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.msg").value("成功"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data.total").isString())
                .andExpect(jsonPath("$.data.totalPages").isString())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").value("101"))
                .andExpect(jsonPath("$.data.totalPages").value("11"))
                .andExpect(jsonPath("$.data.records.length()").value(10))
                .andExpect(jsonPath("$.data.records[0].tagId").isString())
                .andExpect(jsonPath("$.data.records[0].slug").value("java-1"))
                .andExpect(jsonPath("$.data.records[0].createTime").value("2026-10-29 10:00"))
                .andExpect(jsonPath("$.data.records[0].updateTime").value("2026-10-29 10:01"));
        mvc.perform(get(TAGS).param("page", "2").param("pageSize", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPages").value("2"))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].tagName").value("Java101"));
        mvc.perform(get(TAGS).param("page", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(12))
                .andExpect(jsonPath("$.data.total").value("101"))
                .andExpect(jsonPath("$.data.records").isEmpty());
    }

    /**
     * 通过标签接口验证首页、完整末页、不足一页的末页和每页条数大于总数的情况。
     *
     * @param page 请求页码
     * @param pageSize 每页条数
     * @param totalPages 预期总页数
     * @param ids 按顺序返回的标签 ID
     * @param jdbc 当前测试的内存库
     */
    @ParameterizedTest
    @CsvSource({
            "1, 3, 4, '1,2,3'",
            "3, 4, 3, '9,10,11,12'",
            "2, 7, 2, '8,9,10,11,12'",
            "1, 15, 1, '1,2,3,4,5,6,7,8,9,10,11,12'"
    })
    void checksTagPageBoundaries(int page, int pageSize, String totalPages, String ids,
                                 @Autowired JdbcTemplate jdbc) throws Exception {
        // 1. 倒序插入，检查分页是否按主键升序返回。
        jdbc.execute("""
                INSERT INTO blog_tag(tag_id, tag_name, slug)
                SELECT X, CONCAT('Java', X), CONCAT('java-', X) FROM SYSTEM_RANGE(12, 1, -1)
                """);

        // 2. 同时核对分页统计和客户端收到的完整 ID 顺序。
        String[] expectedIds = ids.split(",");
        ResultActions result = mvc.perform(get(TAGS).param("page", String.valueOf(page))
                        .param("pageSize", String.valueOf(pageSize)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(page))
                .andExpect(jsonPath("$.data.pageSize").value(pageSize))
                .andExpect(jsonPath("$.data.total").value("12"))
                .andExpect(jsonPath("$.data.totalPages").value(totalPages))
                .andExpect(jsonPath("$.data.records.length()").value(expectedIds.length));
        for (int index = 0; index < expectedIds.length; index++) {
            result.andExpect(jsonPath("$.data.records[" + index + "].tagId").value(expectedIds[index]));
        }
    }

    /**
     * 后台查询包含隐藏分类，排序值相同时结果顺序保持稳定。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void includesHiddenCategoriesInStableOrder(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, category_name, slug, sort_order, status)
                VALUES (1, 'Java', 'java', 2, 1), (3, 'SQL', 'sql', 1, 1), (2, 'Go', 'go', 1, 0)
                """);
        mvc.perform(get(CATEGORIES)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(3))
                .andExpect(jsonPath("$.data.records[0].updateTime").value("2026-10-29 10:01"))
                .andExpect(jsonPath("$.data.records[0].status").value(0))
                .andExpect(jsonPath("$.data.records[0].categoryId").isString())
                .andExpect(jsonPath("$.data.records[0].categoryId").value("2"))
                .andExpect(jsonPath("$.data.records[1].categoryId").value("3"))
                .andExpect(jsonPath("$.data.records[2].categoryId").value("1"));
    }

    /**
     * 标签名中的通配符按普通字符匹配。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void matchesLiteralTagNames(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_tag(tag_id, tag_name, slug)
                VALUES (1, 'A%_B', 'a'), (2, 'AxB', 'b'), (3, 'A%xB', 'c')
                """);
        mvc.perform(get(TAGS).param("keyword", "  %_  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value("1"))
                .andExpect(jsonPath("$.data.records[0].tagId").value("1"));
    }

    /**
     * 分类名中的通配符按普通字符匹配。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void matchesLiteralCategoryNames(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.update("INSERT INTO blog_category(category_id, category_name, slug) VALUES (1, ?, 'a'), (2, ?, 'b'), (3, ?, 'c')",
                "A\\%_B", "A\\xyB", "A%_B");
        mvc.perform(get(CATEGORIES).param("keyword", "\\%_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value("1"))
                .andExpect(jsonPath("$.data.records[0].categoryId").value("1"));
    }

    /**
     * 先按状态和关键词筛选分类，再统计总数并分页。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void filtersCategoriesBeforePaging(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, category_name, slug, sort_order, status)
                VALUES (1, 'Java', 'java', 1, 1), (2, 'Go', 'go', 2, 0),
                       (3, 'Java基础', 'basic', 3, 0), (4, 'Java进阶', 'advanced', 4, 0)
                """);
        mvc.perform(get(CATEGORIES).param("keyword", " Java ").param("status", "0")
                        .param("page", "2").param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value("2"))
                .andExpect(jsonPath("$.data.totalPages").value("2"))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].categoryId").value("4"));
    }

    /**
     * 分页参数或筛选条件不合法时应返回参数错误。
     */
    @Test
    void rejectsInvalidFilters() throws Exception {
        for (String path : new String[]{TAGS, CATEGORIES}) {
            for (String[] param : new String[][]{{"page", "0"}, {"page", "100001"}, {"pageSize", "0"},
                    {"pageSize", "101"}, {"keyword", "   "}, {"keyword", "a".repeat(101)}}) {
                mvc.perform(get(path).param(param[0], param[1]))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
            }
        }
        mvc.perform(get(CATEGORIES).param("status", "2")).andExpect(status().isBadRequest());
    }

    /**
     * 修改分类资料时保留原来的展示状态。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void editsCategoryWithoutChangingVisibility(@Autowired JdbcTemplate jdbc) throws Exception {
        mvc.perform(post(CATEGORIES + "/add").contentType("application/json").content("""
                {"categoryName":" 技术 ","slug":"Tech-1","description":"介绍"}
                """)).andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.data.categoryName").value("技术"))
                .andExpect(jsonPath("$.data.sortOrder").value(0))
                .andExpect(jsonPath("$.data.status").value(1));
        Long id = jdbc.queryForObject("SELECT category_id FROM blog_category", Long.class);
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(CATEGORIES + "/BatchUpdateStatus").contentType("application/json").content("""
                    {"ids":["%d"],"status":0}
                    """.formatted(id))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
        }
        mvc.perform(put(CATEGORIES + "/update/" + id).contentType("application/json").content("""
                {"categoryName":"后端","slug":"Back-End","description":null,"sortOrder":-2}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value(0));
        mvc.perform(get(CATEGORIES + "/detail/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.sortOrder").value(-2))
                .andExpect(jsonPath("$.data.slug").value("Back-End"));
    }

    /**
     * 标签资料可以修改，名称或别名冲突时应拒绝保存。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void editsTagAndReportsConflicts(@Autowired JdbcTemplate jdbc) throws Exception {
        mvc.perform(post(TAGS + "/add").contentType("application/json").content("""
                {"tagName":"Java","slug":"Java"}
                """)).andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.data.tagId").isString());
        Long id = jdbc.queryForObject("SELECT tag_id FROM blog_tag", Long.class);
        jdbc.update("INSERT INTO blog_article_tag VALUES (10, ?)", id);
        mvc.perform(put(TAGS + "/update/" + id).contentType("application/json").content("""
                {"tagName":"Spring","slug":"Spring"}
                """)).andExpect(status().isOk());
        mvc.perform(get(TAGS + "/detail/" + id)).andExpect(jsonPath("$.data.tagName").value("Spring"));
        assertEquals(id, jdbc.queryForObject("SELECT tag_id FROM blog_article_tag", Long.class));
        mvc.perform(post(TAGS + "/add").contentType("application/json").content("""
                {"tagName":"Spring","slug":"other"}
                """)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UNIQUE_CONFLICT"))
                .andExpect(jsonPath("$.errors[0].field").value("tagName"));
    }

    /**
     * 批量删除中有无效目标时保留原有文章关联。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void validatesAllTargetsBeforeDetachingArticles(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, status) VALUES (1,1),(2,1),(3,1);
                INSERT INTO blog_tag(tag_id) VALUES (1),(2),(3);
                INSERT INTO blog_article VALUES (10,1),(11,3);
                INSERT INTO blog_article_tag VALUES (10,1),(10,2),(10,3);
                """);
        for (String path : List.of(TAGS, CATEGORIES)) {
            mvc.perform(post(path + "/BatchDelete").contentType("application/json")
                    .content("{\"ids\":[\"1\",\"4\"]}")).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM blog_article_tag", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(category_id) FROM blog_article", Integer.class));
        for (String path : List.of(TAGS, CATEGORIES)) {
            mvc.perform(post(path + "/BatchDelete").contentType("application/json")
                    .content("{\"ids\":[\"1\",\"2\"]}")).andExpect(status().isOk());
            mvc.perform(get(path + "/detail/1")).andExpect(status().isNotFound());
        }
        assertEquals(3, jdbc.queryForObject("SELECT tag_id FROM blog_article_tag", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM blog_article", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT SUM(category_id) FROM blog_article", Integer.class));
    }

    /**
     * 写入内容或目标ID不合法时拒绝修改。
     */
    @Test
    void rejectsInvalidWritesAndIds() throws Exception {
        for (String id : List.of("0", "01", "-1", "+2", "9223372036854775808")) {
            mvc.perform(get(TAGS + "/detail/" + id)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        for (String ids : List.of("[]", "[1]", "[null]", "[\"01\"]", "[\"1\",\"1\"]",
                "[\"1\"],\"status\":1", "[" + "\"1\",".repeat(100) + "\"2\"]")) {
            mvc.perform(post(TAGS + "/BatchDelete").contentType("application/json").content("{\"ids\":" + ids + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        for (String value : List.of("null", "2", "true", "1.0", "\"1\"")) {
            mvc.perform(put(CATEGORIES + "/BatchUpdateStatus").contentType("application/json")
                    .content("{\"ids\":[\"1\"],\"status\":" + value + "}")).andExpect(status().isBadRequest());
        }
        for (String fields : List.of("\"sortOrder\":1", "\"description\":null", "\"description\":null,\"sortOrder\":1,\"status\":0")) {
            mvc.perform(put(CATEGORIES + "/update/1").contentType("application/json")
                    .content("{\"categoryName\":\"A\",\"slug\":\"a\"," + fields + "}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post(TAGS + "/add").contentType("application/json").content("""
                {"tagName":"Java","slug":"a--b"}
                """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("slug"));
    }

    /**
     * 完整排序必须包含隐藏分类，缺少记录时不改动顺序。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void sortsCompleteCategoryListIncludingHiddenRows(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id,category_name,sort_order,status)
                VALUES (5,'Java',10,1),(7,'Go',20,0)
                """);
        mvc.perform(get(CATEGORIES + "/sort-order")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[1].id").value("7")).andExpect(jsonPath("$.data[1].label").value("Go"));
        mvc.perform(put(CATEGORIES + "/BatchUpdateSortOrder").contentType("application/json")
                .content("{\"ids\":[\"5\"]}")).andExpect(status().isBadRequest());
        mvc.perform(put(CATEGORIES + "/BatchUpdateSortOrder").contentType("application/json")
                .content("{\"ids\":[\"7\",\"5\"]}")).andExpect(status().isOk());
        mvc.perform(get(CATEGORIES + "/sort-order")).andExpect(jsonPath("$.data[0].id").value("7"))
                .andExpect(jsonPath("$.data[0].sortOrder").value(0))
                .andExpect(jsonPath("$.data[1].sortOrder").value(1));
    }

    /**
     * 删除指定标签时只解除该标签的关联。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void deletesSingleTag(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.update("INSERT INTO blog_tag(tag_id, tag_name, slug) VALUES (1,'Go','go')");
        mvc.perform(post(TAGS + "/BatchDelete").contentType("application/json")
                .content("{\"ids\":[\"1\"]}")).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM blog_tag", Integer.class));
    }

    /**
     * 已移除的旧路由不能继续访问。
     */
    @Test
    void rejectsRemovedRoutes() throws Exception {
        for (String path : List.of(TAGS, CATEGORIES)) {
            mvc.perform(post(path)).andExpect(status().isMethodNotAllowed());
            mvc.perform(get(path + "/1")).andExpect(status().isNotFound())
                    .andExpect(result -> assertNull(result.getHandler()));
            mvc.perform(put(path + "/1")).andExpect(status().isNotFound());
            mvc.perform(post(path + "/batch-delete")).andExpect(status().isNotFound());
        }
        mvc.perform(put(CATEGORIES + "/batch-status")).andExpect(status().isNotFound());
        mvc.perform(put(CATEGORIES + "/sort-order")).andExpect(status().isMethodNotAllowed());
    }

    /**
     * 创建成功记录新主键，失败记录结果，两种情况都不保存请求头。
     *
     * @param jdbc 当前用例的内存库访问对象
     * @param mapper 应用使用的 JSON 映射器
     */
    @Test
    void auditsCreatedIdAndFailureWithoutSavingHeaders(@Autowired JdbcTemplate jdbc,
                                                        @Autowired JsonMapper mapper) throws Exception {
        String json = "{\"tagName\":\"Java\",\"slug\":\"java\"}";
        mvc.perform(post(TAGS + "/add").contentType("application/json").header("Authorization", "private")
                .content(json)).andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(content().contentTypeCompatibleWith("application/json"));
        Long id = jdbc.queryForObject("SELECT tag_id FROM blog_tag", Long.class);
        mvc.perform(get(TAGS + "/detail/" + id)).andExpect(status().isOk());
        mvc.perform(post(TAGS + "/add").contentType("application/json").content(json))
                .andExpect(status().isConflict());
        mvc.perform(post(TAGS + "/add").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());

        await().untilAsserted(() -> assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_operation_log WHERE user_id=?", Integer.class, userId)));
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM sys_operation_log WHERE user_id=? AND result=1", userId);
        assertEquals("blog:tag", row.get("operation_target"));
        assertEquals("create", row.get("operation_type"));
        assertEquals("blog:tag:create", row.get("permission_code"));
        assertEquals(id, row.get("target_id"));
        assertEquals("127.0.0.1", row.get("ip_address"));
        assertEquals(mapper.readTree("{\"tagDTO\":" + json + "}"), mapper.readTree((String) row.get("operation_data")));
        Map<String, Object> failure = jdbc.queryForMap(
                "SELECT * FROM sys_operation_log WHERE user_id=? AND result=0", userId);
        assertNull(failure.get("target_id"));
        assertEquals("UNIQUE_CONFLICT", failure.get("error_message"));
    }

    /**
     * 单个目标与批量目标分别记录，避免将整批操作归到一个主键。
     *
     * @param jdbc 当前用例的内存库访问对象
     * @param mapper 应用使用的 JSON 映射器
     */
    @Test
    void auditsSingleAndMultipleTargets(@Autowired JdbcTemplate jdbc, @Autowired JsonMapper mapper) throws Exception {
        jdbc.execute("INSERT INTO blog_category(category_id, status) VALUES (1,1),(2,1)");
        mvc.perform(put(CATEGORIES + "/BatchUpdateStatus").contentType("application/json")
                .content("{\"ids\":[\"1\"],\"status\":0}")).andExpect(status().isOk());
        mvc.perform(post(CATEGORIES + "/BatchDelete").contentType("application/json")
                .content("{\"ids\":[\"2\",\"1\"]}")).andExpect(status().isOk());

        await().untilAsserted(() -> assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_operation_log WHERE user_id=?", Integer.class, userId)));
        Map<String, Object> single = jdbc.queryForMap(
                "SELECT * FROM sys_operation_log WHERE user_id=? AND operation_type='status'", userId);
        assertEquals(1L, single.get("target_id"));
        assertEquals("blog:category:update", single.get("permission_code"));
        assertEquals(0, mapper.readTree((String) single.get("operation_data")).at("/statusDTO/status").intValue());
        Map<String, Object> batch = jdbc.queryForMap(
                "SELECT * FROM sys_operation_log WHERE user_id=? AND operation_type='batch-delete'", userId);
        assertNull(batch.get("target_id"));
        assertEquals(mapper.readTree("{\"ids\":[\"2\",\"1\"],\"count\":2}"),
                mapper.readTree((String) batch.get("operation_data")));
    }

    /**
     * 审计记录使用数据库生成的主键，并保留操作发生时间。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void insertsAuditWithGeneratedIdAndOriginalTime(@Autowired JdbcTemplate jdbc) {
        LocalDateTime time = LocalDateTime.of(2026, 10, 29, 10, 1, 2, 123_000_000);
        SysOperationLog record = SysOperationLog.builder()
                .userId(userId).operationTarget("blog:tag").operationType("create")
                .result(1).operationTime(time).build();

        assertEquals(1, operationLogMapper.insert(record));
        assertEquals(time, jdbc.queryForObject(
                "SELECT operation_time FROM sys_operation_log WHERE log_id=? AND user_id=?",
                LocalDateTime.class, record.getLogId(), userId));
    }

    /**
     * 异步写日志失败时，已完成的业务更新仍然成功。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void logWriteFailureDoesNotChangeUpdateResult(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.update("INSERT INTO blog_tag(tag_id, tag_name, slug) VALUES (8, 'Java', 'java')");
        doThrow(new DataAccessResourceFailureException("audit unavailable")).when(operationLogMapper)
                .insert(argThat((SysOperationLog record) -> record != null && record.getUserId() == userId));

        mvc.perform(put(TAGS + "/update/8").contentType("application/json")
                        .content("{\"tagName\":\"Spring\",\"slug\":\"spring\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tagName").value("Spring"));
        verify(operationLogMapper, timeout(5000)).insert(argThat((SysOperationLog record) -> record != null
                && record.getUserId() == userId && Long.valueOf(8).equals(record.getTargetId())
                && "update".equals(record.getOperationType())));
        assertEquals("Spring", jdbc.queryForObject("SELECT tag_name FROM blog_tag WHERE tag_id=8", String.class));
    }
}
