package com.xuan.config;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.auth.ProfilePatchDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.json.deserializer.TimeDeserializer;
import com.xuan.json.mixin.PageMixin;
import com.xuan.json.mixin.UserPatchMixin;
import com.xuan.json.serializer.ResponseNumberModifier;
import com.xuan.time.ApiTimeFormats;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.ext.javatime.ser.LocalDateSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Jackson 全局配置，统一请求字段类型、分页响应和日期时间格式。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

    /**
     * JSON 请求按声明的类型读取。保留查询参数的 MVC 转换规则。
     *
     * @return 拒绝多余字段和标量隐式转换的配置
     */
    @Bean
    JsonMapperBuilderCustomizer strictRequestFields() {
        return builder -> builder
                .addMixIn(ProfilePatchDTO.class, UserPatchMixin.class)
                .addMixIn(UserPatchDTO.class, UserPatchMixin.class)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                        DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES)
                .withCoercionConfig(LogicalType.Integer, config -> config
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .withCoercionConfig(LogicalType.Textual, config -> config
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }

    /**
     * 统一大整数的响应格式，直接返回 MyBatis-Plus 的 Page 时只展示约定的分页字段。
     *
     * @return 统一分页字段名和数值格式的 Jackson 模块
     */
    @Bean
    SimpleModule responseModule() {
        return new SimpleModule("api-response")
                .setMixInAnnotation(Page.class, PageMixin.class)
                .setSerializerModifier(new ResponseNumberModifier());
    }

    /**
     * JSON 输入和输出共用 MVC 的严格格式，空字符串不能替代显式的 null。
     *
     * @param formats 接口日期与时间格式
     * @return 日期、时间和日期时间的读写模块
     */
    @Bean
    SimpleModule javaTimeModule(ApiTimeFormats formats) {
        SimpleModule module = new SimpleModule("api-time");
        module.addSerializer(new LocalDateTimeSerializer(formats.getDateTime()));
        module.addDeserializer(LocalDateTime.class, new TimeDeserializer<>(formats::parseDateTime));
        module.addSerializer(new LocalDateSerializer(formats.getDate()));
        module.addDeserializer(LocalDate.class, new TimeDeserializer<>(formats::parseDate));
        module.addSerializer(new LocalTimeSerializer(formats.getTime()));
        module.addDeserializer(LocalTime.class, new TimeDeserializer<>(formats::parseTime));
        return module;
    }
}
