package com.xuan.handler;

import com.xuan.config.ApiTimeFormats;
import com.xuan.dto.ConfigDTO;
import com.xuan.dto.ExperienceDTO;
import com.xuan.dto.VisitorBlockDTO;
import com.xuan.entity.article.BlogTag;
import com.xuan.entity.site.BlogSiteConfig;
import com.xuan.mapper.article.TagMapper;
import com.xuan.mapper.site.ConfigMapper;
import com.xuan.mapper.site.OwnerProfileMapper;
import com.xuan.mapper.site.SocialMapper;
import com.xuan.model.stats.StatsRange;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.ISiteService;
import com.xuan.service.site.impl.SiteServiceImpl;
import com.xuan.vo.auth.MobileSessionVO;
import com.xuan.vo.stats.TrendVO;
import com.xuan.vo.system.LogVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.core.convert.ConversionService;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证接口时间格式、统计日界和数据库时间填充使用同一套应用配置。
 */
@SpringBootTest(properties = {
        "app.database-zone=UTC",
        "spring.mvc.format.date=dd/MM/yyyy",
        "spring.mvc.format.time=HH.mm.ss",
        "spring.mvc.format.date-time=yyyy/MM/dd HH:mm:ss.SSS",
        "spring.datasource.url=jdbc:h2:mem:timefill;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.druid.validation-query=SELECT 1"
})
class TimeFillTest {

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
     * 数据库所在地区切换夏令时后，报表的首尾边界仍各自对应 UTC 零点。
     *
     * @param databaseClock 使用 UTC 时区的数据库时钟
     */
    @Test
    void convertsEachUtcBoundaryIndependently(@Autowired Clock databaseClock) {
        // 1. 数据库也使用 UTC 时，两个边界都是本地零点。
        LocalDate date = LocalDate.of(2024, 3, 10);
        StatsRange utc = StatsRange.ofUtcDays(date, date, null, databaseClock.getZone());
        assertThat(utc.getBegin()).isEqualTo(date.atStartOfDay());
        assertThat(utc.getEnd()).isEqualTo(date.plusDays(1).atStartOfDay());

        // 2. 纽约当地仍是前一天，次日 UTC 零点对应的本地时间已从 19 点变为 20 点。
        Clock clock = Clock.fixed(Instant.parse("2024-03-10T00:15:00Z"), ZoneId.of("America/New_York"));
        assertThat(StatsRange.statisticsDate(clock.instant())).isEqualTo(date);
        StatsRange range = StatsRange.ofUtcDays(date, date, "blog", clock.getZone());
        assertThat(range.getBegin()).isEqualTo(date.minusDays(1).atTime(19, 0));
        assertThat(range.getEnd()).isEqualTo(date.atTime(20, 0));
    }

    /**
     * 修改日期和时间格式后，查询参数、简历表单和趋势响应仍能相互对应。
     *
     * @param mapper 应用共用的 JSON 映射器
     * @param conversionService MVC 查询参数转换服务
     */
    @Test
    void sharesDateAndTimeFormats(@Autowired JsonMapper mapper,
                                  @Autowired @Qualifier("mvcConversionService") ConversionService conversionService) {
        // 1. 闰日应能在不同接口间原样传递。
        String form = """
                {"experienceType":1,"title":"开发","subtitle":null,"logoUrl":null,"content":"项目",
                 "startDate":"29/02/2024","endDate":null,"sortOrder":0,"status":1}
                """;
        LocalDate date = LocalDate.of(2024, 2, 29);
        assertThat(conversionService.convert("29/02/2024", LocalDate.class)).isEqualTo(date);
        assertThat(mapper.readValue(form, ExperienceDTO.class).getStartDate()).isEqualTo(date);
        TrendVO trend = new TrendVO();
        trend.setDate(date);
        assertThat(mapper.valueToTree(trend).path("date").stringValue()).isEqualTo("29/02/2024");

        // 2. 不存在的日期、越界年份和旧格式在两个入口都要拒绝。
        for (String invalid : new String[]{"29/02/2025", "01/01/0999", "2024-02-29", ""}) {
            assertThatThrownBy(() -> conversionService.convert(invalid, LocalDate.class))
                    .isInstanceOf(ConversionFailedException.class);
            assertThatThrownBy(() -> mapper.readValue(form.replace("29/02/2024", invalid), ExperienceDTO.class))
                    .isInstanceOf(JacksonException.class);
        }

        // 3. 不带日期的时间也使用自己的格式。
        LocalTime time = LocalTime.of(8, 30, 1);
        assertThat(conversionService.convert("08.30.01", LocalTime.class)).isEqualTo(time);
        assertThat(mapper.writeValueAsString(time)).isEqualTo("\"08.30.01\"");
        assertThat(mapper.readValue("\"08.30.01\"", LocalTime.class)).isEqualTo(time);
    }

    /**
     * 调整接口日期格式后，已保存的 ISO 建站日期仍能在前后台展示并再次保存。
     *
     * @param jsonMapper 应用共用的 JSON 映射器
     * @param formats 当前接口的日期格式
     */
    @Test
    void separatesStoredAndDisplayedDates(@Autowired JsonMapper jsonMapper, @Autowired ApiTimeFormats formats) {
        // 1. 前后台读取同一份站点设置，均按当前接口格式展示建站日期。
        ConfigMapper configMapper = mock(ConfigMapper.class);
        ISiteService siteService = new SiteServiceImpl(configMapper, mock(OwnerProfileMapper.class),
                mock(SocialMapper.class), mock(SaTokenAuthorization.class), mock(IFileService.class), jsonMapper, formats);
        BlogSiteConfig config = BlogSiteConfig.builder().configKey("site")
                .configValue("""
                        {"title":"站点","description":"","icp":"","publicSecurityRecord":"","startDate":"2024-02-29"}
                        """).build();
        when(configMapper.selectList(any())).thenReturn(List.of(config));
        when(configMapper.selectOne(any())).thenReturn(config);
        when(configMapper.selectById("site")).thenReturn(config);
        Map<String, Object> form = siteService.listSiteConfigs("site").getFirst().getConfigValue();
        assertThat(form.get("startDate")).isEqualTo("29/02/2024");
        assertThat(siteService.getSite("blog").getSite().getStartDate()).isEqualTo("29/02/2024");

        // 2. 写库时使用 ISO 日期，保留表单原值，拒绝不合法的日期。
        ConfigDTO configDTO = new ConfigDTO(form, null, 1);
        siteService.updateSiteConfig("site", configDTO);
        ArgumentCaptor<BlogSiteConfig> saved = ArgumentCaptor.forClass(BlogSiteConfig.class);
        verify(configMapper).insertOrUpdate(saved.capture());
        assertThat(jsonMapper.readTree(saved.getValue().getConfigValue()).get("startDate").asString())
                .isEqualTo("2024-02-29");
        assertThat(form.get("startDate")).isEqualTo("29/02/2024");
        form.put("startDate", "29/02/2025");
        assertThatThrownBy(() -> siteService.updateSiteConfig("site", configDTO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * 只有显式的 null 表示永久封禁，错误格式和非文本值都不得转换成空值。
     *
     * @param mapper 应用共用的 JSON 映射器
     */
    @Test
    void keepsBlockDeadlinePresence(@Autowired JsonMapper mapper) {
        String form = "{\"blockedUntil\":%s}";
        assertThat(mapper.readValue("{}", VisitorBlockDTO.class).hasBlockedUntil()).isFalse();
        VisitorBlockDTO permanent = mapper.readValue(form.formatted("null"), VisitorBlockDTO.class);
        assertThat(permanent.hasBlockedUntil()).isTrue();
        assertThat(permanent.getBlockedUntil()).isNull();
        VisitorBlockDTO temporary = mapper.readValue(form.formatted("\"2026/12/27 08:30:01.123\""), VisitorBlockDTO.class);
        assertThat(temporary.getBlockedUntil()).isEqualTo(LocalDateTime.of(2026, 12, 27, 8, 30, 1, 123_000_000));
        for (String invalid : new String[]{"\"\"", "0", "[2026,12,27,8,30]", "\"2026/02/29 08:30:01.123\""}) {
            assertThatThrownBy(() -> mapper.readValue(form.formatted(invalid), VisitorBlockDTO.class))
                    .isInstanceOf(JacksonException.class);
        }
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
     * @param mapper 生产代码的标签 Mapper
     * @param jdbc 用于创建临时测试表的 JDBC 模板
     */
    @Test
    void fillsAndPersistsTimestamps(@Autowired TagMapper mapper, @Autowired JdbcTemplate jdbc) {
        // 1. 不设置数据库默认时间，确保时间由应用填充。
        jdbc.execute("""
                CREATE TABLE blog_tag (tag_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    tag_name VARCHAR(64), slug VARCHAR(64),
                    create_time TIMESTAMP(3) NOT NULL, update_time TIMESTAMP(3) NOT NULL)
                """);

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
