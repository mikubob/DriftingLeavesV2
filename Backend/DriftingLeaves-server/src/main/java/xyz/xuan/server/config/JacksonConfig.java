package xyz.xuan.server.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.deser.std.FunctionalScalarDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;
import xyz.xuan.pojo.vo.admin.PendingReviewVO;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.TimeZone;

/**
 * Jackson 请求类型和日期时间配置
 */
@Configuration
public class JacksonConfig implements JsonMapperBuilderCustomizer {

    /**
     * 配置 JSON 日期格式和字段类型转换规则
     *
     * @param builder 接口 JSON 映射器构建器
     */
    @Override
    public void customize(JsonMapper.Builder builder) {
        configureJsonTime(builder);
        // 待审数只展示已授权项目，保留已授权的零值。
        builder.withConfigOverride(PendingReviewVO.class, config -> config
                .setInclude(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.USE_DEFAULTS)));
        builder.enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        builder.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        builder.withCoercionConfig(LogicalType.Textual, config -> config
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
        builder.withCoercionConfig(LogicalType.Integer, config -> config
                .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail));
    }

    /**
     * 接口和业务缓存共用北京时间和日期格式
     *
     * @param builder JSON 映射器构建器
     */
    static void configureJsonTime(JsonMapper.Builder builder) {
        SimpleModule dateTimeModule = new SimpleModule();
        dateTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(TimeConfig.DATE_TIME_FORMATTER));
        // 日期和日期时间仅接受指定格式的字符串
        dateTimeModule.addDeserializer(LocalDate.class, new FunctionalScalarDeserializer<>(LocalDate.class,
                (parser, context) -> LocalDate.parse(parser.getString())));
        dateTimeModule.addDeserializer(LocalDateTime.class, new FunctionalScalarDeserializer<>(LocalDateTime.class,
                (parser, context) -> LocalDateTime.parse(parser.getString(), TimeConfig.DATE_TIME_FORMATTER)));
        builder.defaultTimeZone(TimeZone.getTimeZone(TimeConfig.ZONE_ID))
                .addModule(dateTimeModule);
    }
}
