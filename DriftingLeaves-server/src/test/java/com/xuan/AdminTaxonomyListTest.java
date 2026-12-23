package com.xuan;

import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import com.xuan.controller.Admin.AdminCategoryController;
import com.xuan.controller.Admin.AdminTagController;
import com.xuan.handle.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.database-zone=Asia/Shanghai",
        "spring.datasource.url=jdbc:h2:mem:tagpage;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
@Transactional
class AdminTaxonomyListTest {
    private static final String TAGS = "/admin/tags";
    private static final String CATEGORIES = "/admin/categories";
    private MockMvc mvc;

    @BeforeAll
    static void seed(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE blog_tag (tag_id BIGINT PRIMARY KEY, tag_name VARCHAR(64), slug VARCHAR(64),
                    create_time TIMESTAMP(3) DEFAULT '2026-10-29 10:00:00.000',
                    update_time TIMESTAMP(3) DEFAULT '2026-10-29 10:01:01.123');
                CREATE TABLE blog_category (category_id BIGINT PRIMARY KEY, category_name VARCHAR(64),
                    slug VARCHAR(64), description VARCHAR(255), sort_order INT, status INT,
                    create_time TIMESTAMP(3) DEFAULT '2026-10-29 10:00:00.000',
                    update_time TIMESTAMP(3) DEFAULT '2026-10-29 10:01:01.123');
                """);
    }

    @BeforeEach
    void setup(@Autowired AdminTagController adminTagController,
               @Autowired AdminCategoryController adminCategoryController,
               @Autowired GlobalExceptionHandler globalExceptionHandler,
               @Autowired JsonMapper mapper) {
        mvc = MockMvcBuilders.standaloneSetup(adminTagController, adminCategoryController)
                .setMessageConverters(new JacksonJsonHttpMessageConverter(mapper))
                .setControllerAdvice(globalExceptionHandler).build();
    }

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

    @Test
    void requiresLogin(@Autowired WebApplicationContext context) throws Exception {
        MockMvc securedMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new SaTokenContextFilterForJakartaServlet()).build();
        securedMvc.perform(get(TAGS)).andExpect(status().isUnauthorized());
        securedMvc.perform(get(CATEGORIES)).andExpect(status().isUnauthorized());
    }

    @Test
    void returnsEmptyArrays() throws Exception {
        for (String path : new String[]{TAGS, CATEGORIES}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isArray()).andExpect(jsonPath("$.data").isEmpty());
        }
    }

    @Test
    void returnsAllTagsInIdOrder(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_tag(tag_id, tag_name, slug)
                SELECT X, CONCAT('Java', X), CONCAT('java-', X) FROM SYSTEM_RANGE(101, 1, -1)
                """);
        mvc.perform(get(TAGS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.msg").value("成功"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(jsonPath("$.data.length()").value(101))
                .andExpect(jsonPath("$.data[0].tagId").isString())
                .andExpect(jsonPath("$.data[0].slug").value("java-1"))
                .andExpect(jsonPath("$.data[100].tagName").value("Java101"))
                .andExpect(jsonPath("$.data[0].createTime").value("2026-10-29 10:00"))
                .andExpect(jsonPath("$.data[0].updateTime").value("2026-10-29 10:01"));
    }

    @Test
    void includesHiddenCategoriesInStableOrder(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                INSERT INTO blog_category(category_id, category_name, slug, sort_order, status)
                VALUES (1, 'Java', 'java', 2, 1), (3, 'SQL', 'sql', 1, 1), (2, 'Go', 'go', 1, 0)
                """);
        mvc.perform(get(CATEGORIES)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].updateTime").value("2026-10-29 10:01"))
                .andExpect(jsonPath("$.data[0].status").value(0))
                .andExpect(jsonPath("$.data[0].categoryId").isString())
                .andExpect(jsonPath("$.data[0].categoryId").value("2"))
                .andExpect(jsonPath("$.data[1].categoryId").value("3"))
                .andExpect(jsonPath("$.data[2].categoryId").value("1"));
    }
}
