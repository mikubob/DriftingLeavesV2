package com.xuan.controller.site;

import com.xuan.handler.GlobalExceptionHandler;
import com.xuan.service.system.IRateLimitService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 使用 H2 验证简历分页、公开字段和正文过滤，限流由真实 HTTP 测试覆盖。
 */
@SpringBootTest(properties = {
        "app.sites.cv-base-url=https://cv.test/resume",
        "spring.datasource.url=jdbc:h2:mem:cv;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
@Transactional
class CvControllerTest {

    private static final String EXPERIENCES = "/cv/experiences";
    private static final String SKILLS = "/cv/skills";
    private MockMvc mvc;

    @MockitoBean
    private IRateLimitService rateLimitService;

    /**
     * 创建经历和技能分页所需的内存表。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE cv_experience(experience_id BIGINT PRIMARY KEY, experience_type INT, title VARCHAR,
                    subtitle VARCHAR, logo_url VARCHAR, content VARCHAR, start_date DATE, end_date DATE,
                    sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                CREATE TABLE cv_skill(skill_id BIGINT PRIMARY KEY, name VARCHAR, description VARCHAR, icon VARCHAR,
                    sort_order INT, status INT, create_time TIMESTAMP, update_time TIMESTAMP);
                """);
    }

    /**
     * 准备公开与隐藏记录，并按应用配置组装简历接口。
     *
     * @param controller 简历控制器
     * @param handler 统一异常处理器
     * @param mapper 应用使用的 JSON 映射器
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeEach
    void setup(@Autowired CvController controller, @Autowired GlobalExceptionHandler handler,
               @Autowired JsonMapper mapper, @Autowired JdbcTemplate jdbc) {
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .defaultRequest(get("/").header("Origin", "https://cv.test"))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(mapper))
                .setControllerAdvice(handler).build();
        jdbc.execute("""
                INSERT INTO cv_experience(experience_id,experience_type,title,subtitle,logo_url,content,
                    start_date,end_date,sort_order,status) VALUES
                    (1,0,'隐藏',NULL,NULL,'隐藏正文','2018-09-01',NULL,0,0),
                    (2,1,'公司','实习','bad url','开发','2024-07-01','2024-08-31',3,1),
                    (5,0,'学校乙',NULL,NULL,'研究生','2024-09-01',NULL,2,1),
                    (4,0,'学校甲','计算机','https://img.test/logo.png','**本科**','2020-09-01','2024-06-30',2,1),
                    (9007199254740993,2,'项目',NULL,NULL,'开源','2025-01-02',NULL,1,1);
                INSERT INTO cv_skill(skill_id,name,description,icon,sort_order,status) VALUES
                    (1,'隐藏',NULL,NULL,0,0),(3,'SQL',NULL,'https://img.test/sql.png',2,1),
                    (2,'Java','服务开发','java',2,1),(9007199254740993,'Git',NULL,NULL,1,1);
                """);
    }

    /**
     * 公开经历列表不能返回后台维护字段或未公开的记录。
     */
    @Test
    void returnsOnlyPublicExperienceFields() throws Exception {
        mvc.perform(get(EXPERIENCES)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").isString())
                .andExpect(jsonPath("$.data.total").value("4"))
                .andExpect(jsonPath("$.data.totalPages").isString())
                .andExpect(jsonPath("$.data.records.length()").value(4))
                .andExpect(jsonPath("$.data.records[0].experienceId").isString())
                .andExpect(jsonPath("$.data.records[0].experienceId").value("9007199254740993"))
                .andExpect(jsonPath("$.data.records[0].experienceType").value(2))
                .andExpect(jsonPath("$.data.records[0].startDate").value("2025-01-02"))
                .andExpect(jsonPath("$.data.records[0].endDate").value(nullValue()))
                .andExpect(jsonPath("$.data.records[0].subtitle").value(nullValue()))
                .andExpect(jsonPath("$.data.records[0].logoUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.records[1].length()").value(9))
                .andExpect(jsonPath("$.data.records[1].title").value("学校甲"))
                .andExpect(jsonPath("$.data.records[1].subtitle").value("计算机"))
                .andExpect(jsonPath("$.data.records[1].logoUrl").value("https://img.test/logo.png"))
                .andExpect(jsonPath("$.data.records[1].endDate").value("2024-06-30"))
                .andExpect(jsonPath("$.data.records[1].sortOrder").value(2))
                .andExpect(jsonPath("$.data.records[1].htmlContent").value(containsString("<strong>本科</strong>")))
                .andExpect(jsonPath("$.data.records[3].logoUrl").value(nullValue()));
    }

    /**
     * 按经历类型筛选后再计数，排序值相同时按经历ID确定顺序。
     */
    @Test
    void filtersBeforeCountingAndBreaksTiesByExperienceId() throws Exception {
        for (int page = 1; page <= 2; page++) {
            mvc.perform(get(EXPERIENCES).param("experienceType", "0")
                            .param("page", String.valueOf(page)).param("pageSize", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value("2"))
                    .andExpect(jsonPath("$.data.totalPages").value("2"))
                    .andExpect(jsonPath("$.data.records.length()").value(1))
                    .andExpect(jsonPath("$.data.records[0].experienceId").value(String.valueOf(3 + page)));
        }
        mvc.perform(get(EXPERIENCES).param("experienceType", "1"))
                .andExpect(jsonPath("$.data.total").value("1"))
                .andExpect(jsonPath("$.data.records[0].title").value("公司"));
        mvc.perform(get(EXPERIENCES).param("experienceType", "2"))
                .andExpect(jsonPath("$.data.total").value("1"))
                .andExpect(jsonPath("$.data.records[0].title").value("项目"));
    }

    /**
     * 经历正文渲染为 HTML 后移除危险内容，保留安全格式。
     *
     * @param jdbc 当前用例的内存库访问对象
     * @param mapper 应用使用的 JSON 映射器
     */
    @Test
    void cleansRenderedMarkdown(@Autowired JdbcTemplate jdbc, @Autowired JsonMapper mapper) throws Exception {
        jdbc.update("UPDATE cv_experience SET content=? WHERE experience_type=2", """
                ## 项目介绍

                - **上线** [文档](https://example.org/doc)
                - ![架构](https://img.test/diagram.png)
                - [危险](javascript:alert%281%29) ![图片](data:text/html,evil)

                - [x] 验收
                - [ ] 交付

                | 版本 | 说明 |
                | --- | --- |
                | v1 | https://example.org/v1 |

                <a href="https://actual.test/x">https://name.test/a</a> https://outside.test/
                <code>curl https://docs.test/</code>

                <input type="text" autofocus onfocus="evil()">
                <a href="mailto:author@example.org">邮箱</a>
                <a href="ftp://example.org">文件</a>
                <script>alert(1)</script>

                <img src="https://img.test/photo.png" onerror="alert(2)">
                <a href="jav&#x61;script:alert(3)" onclick="evil()">链接</a>
                <iframe src="https://evil.test"></iframe>
                """);
        String body = mvc.perform(get(EXPERIENCES).param("experienceType", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String html = mapper.readTree(body).at("/data/records/0/htmlContent").asString();
        assertThat(html).contains("☑ 验收", "☐ 交付", "<table>", "<td>v1</td>", "href=\"https://example.org/v1\"")
                .contains("href=\"https://actual.test/x\"", "href=\"https://outside.test/\"",
                        "<code>curl https://docs.test/</code>")
                .doesNotContain("href=\"https://name.test/a\"")
                .doesNotContain("<input", "onfocus", "mailto:", "ftp:", "evil()");
        assertThat(html).contains("<h2>项目介绍</h2>", "<ul>", "<strong>上线</strong>",
                        "href=\"https://example.org/doc\"", "src=\"https://img.test/diagram.png\"")
                .doesNotContain("**上线**", "<script", "<iframe", "onerror", "onclick", "javascript:", "data:", "alert(");
    }

    /**
     * 按展示顺序分页返回公开技能。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void pagesSkillsInDisplayOrder(@Autowired JdbcTemplate jdbc) throws Exception {
        mvc.perform(get(SKILLS).param("pageSize", "2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value("3"))
                .andExpect(jsonPath("$.data.totalPages").value("2"))
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[0].skillId").isString())
                .andExpect(jsonPath("$.data.records[0].skillId").value("9007199254740993"))
                .andExpect(jsonPath("$.data.records[0].icon").value(nullValue()))
                .andExpect(jsonPath("$.data.records[0].description").value(nullValue()))
                .andExpect(jsonPath("$.data.records[1].length()").value(5))
                .andExpect(jsonPath("$.data.records[1].skillId").value("2"))
                .andExpect(jsonPath("$.data.records[1].name").value("Java"))
                .andExpect(jsonPath("$.data.records[1].description").value("服务开发"))
                .andExpect(jsonPath("$.data.records[1].icon").value("java"))
                .andExpect(jsonPath("$.data.records[1].sortOrder").value(2));
        mvc.perform(get(SKILLS).param("pageSize", "2").param("page", "2"))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].skillId").value("3"))
                .andExpect(jsonPath("$.data.records[0].icon").value("https://img.test/sql.png"));
        jdbc.update("UPDATE cv_skill SET icon='javascript:evil()'");
        mvc.perform(get(SKILLS)).andExpect(jsonPath("$.data.records[0].icon").value(nullValue()));
    }

    /**
     * 页码超过末页时返回空记录，保留实际总数。
     */
    @Test
    void returnsEmptyRecordsPastTheLastPage() throws Exception {
        for (String path : new String[]{EXPERIENCES, SKILLS}) {
            mvc.perform(get(path).param("page", "100000").param("pageSize", "100"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.page").value(100000))
                    .andExpect(jsonPath("$.data.totalPages").value("1"))
                    .andExpect(jsonPath("$.data.records").isEmpty());
        }
    }

    /**
     * 全部记录隐藏时，公开列表总数为零。
     *
     * @param jdbc 当前用例的内存库访问对象
     */
    @Test
    void returnsZeroTotalsWhenAllRecordsAreHidden(@Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("UPDATE cv_experience SET status=0; UPDATE cv_skill SET status=0");
        for (String path : new String[]{EXPERIENCES, SKILLS}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value("0"))
                    .andExpect(jsonPath("$.data.totalPages").value("0"))
                    .andExpect(jsonPath("$.data.records").isEmpty());
        }
    }

    /**
     * 拒绝超出约定范围的分页和经历类型参数。
     */
    @Test
    void rejectsInvalidQueryParameters() throws Exception {
        for (String type : new String[]{"-1", "3", "work"}) {
            mvc.perform(get(EXPERIENCES).param("experienceType", type)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("experienceType"));
        }
        for (String path : new String[]{EXPERIENCES, SKILLS}) {
            for (String query : new String[]{"page=0", "page=100001", "page=x", "pageSize=0", "pageSize=101"}) {
                mvc.perform(get(path + "?" + query)).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                        .andExpect(jsonPath("$.errors[0].field").value(query.split("=")[0]));
            }
        }
    }
}
