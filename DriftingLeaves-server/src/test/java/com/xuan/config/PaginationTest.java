package com.xuan.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.entity.article.BlogTag;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在 MySQL 兼容模式下验证自定义页码、每页条数和总记录数。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pagination;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class PaginationTest {

    /**
     * 为分页测试提供标签单表查询。
     */
    interface TagMapper extends BaseMapper<BlogTag> {
    }

    /**
     * 使用连续主键构造固定顺序的测试数据，便于检查分页边界。
     *
     * @param factory 当前测试使用的 SQL 会话工厂
     * @param jdbc 当前用例的内存库访问对象
     */
    @BeforeAll
    static void prepareTags(@Autowired SqlSessionFactory factory, @Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE blog_tag (tag_id BIGINT PRIMARY KEY, tag_name VARCHAR(64),
                    slug VARCHAR(64), create_time TIMESTAMP, update_time TIMESTAMP)
                """);
        jdbc.update("INSERT INTO blog_tag (tag_id) SELECT X FROM SYSTEM_RANGE(1, 12)");
        factory.getConfiguration().addMapper(TagMapper.class);
    }

    /**
     * 覆盖首页、完整末页、不满一页的末页及每页条数大于总数的情况。
     *
     * @param current 请求的页码
     * @param pageSize 每页条数
     * @param expectedPages 预期总页数
     * @param expectedIds 当前页预期的标签 ID 顺序
     * @param factory 当前测试使用的 SQL 会话工厂
     */
    @ParameterizedTest
    @CsvSource({
            "1, 3, 4, '1,2,3'",
            "3, 4, 3, '9,10,11,12'",
            "2, 7, 2, '8,9,10,11,12'",
            "1, 15, 1, '1,2,3,4,5,6,7,8,9,10,11,12'"
    })
    void paginatesTagsInIdOrder(long current, long pageSize, long expectedPages,
                               String expectedIds, @Autowired SqlSessionFactory factory) {
        try (SqlSession session = factory.openSession()) {
            TagMapper mapper = session.getMapper(TagMapper.class);
            LambdaQueryWrapper<BlogTag> query = Wrappers.<BlogTag>lambdaQuery().orderByAsc(BlogTag::getTagId);
            Page<BlogTag> page = mapper.selectPage(new Page<>(current, pageSize), query);
            assertThat(page.getTotal()).isEqualTo(12);
            assertThat(page.getPages()).isEqualTo(expectedPages);
            assertThat(page.getRecords()).extracting(tag -> tag.getTagId().toString())
                    .containsExactly(expectedIds.split(","));
        }
    }
}
