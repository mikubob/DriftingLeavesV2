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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Jackson 全局配置，统一分页响应和日期时间格式。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

    /**
     * 直接返回 MyBatis-Plus 的 Page，按接口约定输出分页字段。
     *
     * @return 统一分页字段名和数值格式的 Jackson 模块
     */
    @Bean
    SimpleModule pageModule() {
        return new SimpleModule("api-page").setMixInAnnotation(Page.class, PageMixin.class);
    }

    /**
     * 映射分页响应字段，记录总数和总页数按十进制字符串输出。
     */
    @JsonIncludeProperties({"page", "pageSize", "total", "totalPages", "records"})
    private interface PageMixin {

        /**
         * 将当前页码映射为 page。
         *
         * @return 当前页码
         */
        @JsonProperty("page")
        long getCurrent();

        /**
         * 将每页条数映射为 pageSize。
         *
         * @return 每页条数
         */
        @JsonProperty("pageSize")
        long getSize();

        /**
         * 读取符合条件的记录总数。
         *
         * @return 记录总数
         */
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        long getTotal();

        /**
         * 将分页结果的总页数映射为 totalPages。
         *
         * @return 总页数
         */
        @JsonProperty("totalPages")
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        long getPages();
    }

    /**
     * 让 JSON 请求和响应与 MVC 参数使用相同的日期时间格式。
     *
     * @param dateTimePattern 日期时间格式
     * @param datePattern 日期格式
     * @param timePattern 时间格式
     * @return 注册日期和时间读写规则的 Jackson 模块
     */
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
