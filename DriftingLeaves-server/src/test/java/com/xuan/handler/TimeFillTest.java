package com.xuan.handler;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogTag;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.system.LogVO;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.core.convert.ConversionService;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 时间填充集成测试 - 使用 H2 内存数据库验证实体时间字段的实际写入结果。
 */
@SpringBootTest(properties = {
        "app.database-zone=UTC",
        "spring.mvc.format.date-time=yyyy/MM/dd HH:mm:ss.SSS",
        "spring.datasource.url=jdbc:h2:mem:timefill;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class TimeFillTest {

    /**
     * 测试专用标签 Mapper，复用 MyBatis-Plus 的新增和按主键更新方法。
     */
    interface TagMapper extends BaseMapper<BlogTag> {
    }

    /**
     * 应用时钟应使用配置的数据库时区。
     *
     * @param clock 应用时钟
     */
    @Test
    void usesConfiguredDatabaseZone(@Autowired Clock clock) {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("UTC"));
    }

    /**
     * 将全局格式改为带毫秒的日期时间，验证查询参数和 JSON 读写都跟随配置。
     *
     * @param mapper 应用共用的 JSON 映射器
     * @param conversionService MVC 查询参数转换服务
     */
    @Test
    void usesConfiguredDateTimeFormat(@Autowired JsonMapper mapper,
                                      @Autowired @Qualifier("mvcConversionService") ConversionService conversionService) {
        String text = "2026/12/27 08:30:01.123";
        LocalDateTime time = LocalDateTime.of(2026, 12, 27, 8, 30, 1, 123_000_000);
        assertThat(conversionService.convert(text, LocalDateTime.class)).isEqualTo(time);
        LogVO log = new LogVO();
        log.setOperationTime(time);
        String json = mapper.writeValueAsString(log);
        assertThat(mapper.readTree(json).path("operationTime").stringValue()).isEqualTo(text);
        assertThat(mapper.readValue(json, LogVO.class).getOperationTime()).isEqualTo(time);

        // 非闰年的 2 月 29 日不能被悄悄改成 2 月 28 日。
        String invalid = "2026/02/29 08:30:01.123";
        assertThatThrownBy(() -> conversionService.convert(invalid, LocalDateTime.class))
                .isInstanceOf(ConversionFailedException.class);
        assertThatThrownBy(() -> mapper.readValue(json.replace(text, invalid), LogVO.class))
                .isInstanceOf(JacksonException.class);

        MobileSessionVO session = MobileSessionVO.builder().authenticatedAt(time).expiresAt(time.plusDays(7)).build();
        assertThat(mapper.valueToTree(session).path("authenticatedAt").stringValue()).isEqualTo(text);
        assertThat(mapper.valueToTree(session).path("expiresAt").stringValue()).isEqualTo("2027/01/03 08:30:01.123");
    }

    /**
     * 通过新增、回读、更新和再次查询验证创建时间受保护、更新时间会刷新。
     *
     * @param factory 测试用 SQL 会话工厂
     * @param jdbc 用于创建临时测试表的 JDBC 模板
     */
    @Test
    void fillsAndPersistsTimestamps(@Autowired SqlSessionFactory factory, @Autowired JdbcTemplate jdbc) {
        // 1. 不设置数据库默认时间，确保时间由应用填充。
        jdbc.execute("""
                CREATE TABLE blog_tag (tag_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    tag_name VARCHAR(64), slug VARCHAR(64),
                    create_time TIMESTAMP(3) NOT NULL, update_time TIMESTAMP(3) NOT NULL)
                """);
        factory.getConfiguration().addMapper(TagMapper.class);
        try (SqlSession session = factory.openSession(true)) {
            TagMapper mapper = session.getMapper(TagMapper.class);
            // 2. 新增时省略时间字段，再回读核对写入结果。
            BlogTag tag = BlogTag.builder().tagName("Java").slug("java").build();
            mapper.insert(tag);
            LocalDateTime created = tag.getCreateTime();
            assertThat(created).isNotNull().isEqualTo(tag.getUpdateTime());
            BlogTag loaded = mapper.selectById(tag.getTagId());
            assertThat(loaded.getCreateTime()).isEqualTo(created);
            assertThat(loaded.getUpdateTime()).isEqualTo(created);

            // 3. 模拟携带旧时间的更新请求，核对两个字段各自的更新策略。
            LocalDateTime old = LocalDateTime.of(2000, 1, 1, 0, 0);
            loaded.setCreateTime(old);
            loaded.setUpdateTime(old);
            loaded.setTagName("Java 21");
            mapper.updateById(loaded);
            BlogTag updated = mapper.selectById(tag.getTagId());
            assertThat(updated.getCreateTime()).isEqualTo(created);
            assertThat(updated.getUpdateTime()).isEqualTo(loaded.getUpdateTime()).isAfter(old);
        }
    }
}
