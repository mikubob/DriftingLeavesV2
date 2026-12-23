package com.xuan.config;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ext.javatime.deser.LocalDateDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Jackson 全局配置，统一分页响应和日期时间格式。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

    /**
     * 直接返回 MyBatis-Plus 的 Page，按接口约定输出分页字段。
     */
    @Bean
    SimpleModule pageModule() {
        return new SimpleModule("api-page").setMixInAnnotation(Page.class, PageMixin.class);
    }

    @JsonIncludeProperties({"page", "pageSize", "total", "totalPages", "records"})
    private interface PageMixin {

        @JsonProperty("page")
        long getCurrent();

        @JsonProperty("pageSize")
        long getSize();

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        long getTotal();

        @JsonProperty("totalPages")
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        long getPages();
    }

    @Bean
    Clock databaseClock(@Value("${app.database-zone}") ZoneId zone) {
        return Clock.system(zone);
    }

    @Bean
    SimpleModule javaTimeModule(@Value("${spring.mvc.format.date-time}") String dateTimePattern,
                                @Value("${spring.mvc.format.date}") String datePattern,
                                @Value("${spring.mvc.format.time}") String timePattern) {
        DateTimeFormatter dateTime = DateTimeFormatter.ofPattern(dateTimePattern);
        DateTimeFormatter date = DateTimeFormatter.ofPattern(datePattern);
        DateTimeFormatter time = DateTimeFormatter.ofPattern(timePattern);

        SimpleModule module = new SimpleModule("api-time");
        module.addSerializer(new LocalDateTimeSerializer(dateTime));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(dateTime));
        module.addSerializer(new LocalDateSerializer(date));
        module.addDeserializer(LocalDate.class, new LocalDateDeserializer(date));
        module.addSerializer(new LocalTimeSerializer(time));
        module.addDeserializer(LocalTime.class, new LocalTimeDeserializer(time));
        return module;
    }
}
