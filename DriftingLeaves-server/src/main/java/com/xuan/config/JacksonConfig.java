package com.xuan.config;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.xuan.dto.auth.ProfilePatchDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.entity.article.BlogCategory;
import com.xuan.entity.article.BlogTag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.ext.javatime.ser.LocalDateSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;
import tools.jackson.databind.ser.std.ToStringSerializer;
import tools.jackson.databind.type.LogicalType;

import java.math.BigInteger;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Function;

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
     * 本人和后台换绑都要先核对权限和新邮箱，再判断验证码是否有效。
     */
    private interface UserPatchMixin {

        /**
         * 换绑码只接受原始字符串，其他输入都不能用于消费验证码。
         *
         * @param emailCode 新邮箱验证码
         */
        @JsonDeserialize(using = EmailCodeDeserializer.class)
        void setEmailCode(String emailCode);
    }

    /**
     * 非文本验证码按无效码处理，不能把数字转换成可用的六位字符串。
     */
    static class EmailCodeDeserializer extends ValueDeserializer<String> {

        /**
         * 保留前导零。无效输入交给换绑流程返回 EMAIL_CODE_INVALID。
         *
         * @param parser 当前字段的 JSON 读取器
         * @param context 反序列化上下文
         * @return 原始文本或代表无效码的空串
         */
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                return parser.getString();
            }
            parser.skipChildren();
            return "";
        }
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
        long getTotal();

        /**
         * 将分页结果的总页数映射为 totalPages。
         *
         * @return 总页数
         */
        @JsonProperty("totalPages")
        long getPages();
    }

    /**
     * JSON 输入和输出共用 MVC 的严格格式，空字符串不能替代显式的 null。
     *
     * @param formats 接口日期与时间格式
     * @return 日期、时间和日期时间的读写模块
     */
    @Bean
    SimpleModule javaTimeModule(TimeConfig.Formats formats) {
        SimpleModule module = new SimpleModule("api-time");
        module.addSerializer(new LocalDateTimeSerializer(formats.getDateTime()));
        module.addDeserializer(LocalDateTime.class, new TimeDeserializer<>(formats::parseDateTime));
        module.addSerializer(new LocalDateSerializer(formats.getDate()));
        module.addDeserializer(LocalDate.class, new TimeDeserializer<>(formats::parseDate));
        module.addSerializer(new LocalTimeSerializer(formats.getTime()));
        module.addDeserializer(LocalTime.class, new TimeDeserializer<>(formats::parseTime));
        return module;
    }

    /**
     * 只接受格式正确的时间文本，避免数字、数组或空串被隐式转换。
     */
    @RequiredArgsConstructor
    private static final class TimeDeserializer<T> extends ValueDeserializer<T> {

        /**
         * 当前日期或时间类型共用的严格解析方法
         */
        private final Function<String, T> parse;

        /**
         * 按目标类型解析时间，非法日期按请求字段错误处理。
         *
         * @param parser 当前字段的 JSON 读取器
         * @param context 反序列化上下文
         * @return 按全局格式解析的日期或时间
         */
        @Override
        public T deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(this, "日期和时间必须为字符串");
            }
            try {
                return parse.apply(parser.getString());
            } catch (DateTimeException | IllegalArgumentException ex) {
                return context.reportInputMismatch(this, "日期或时间不合法");
            }
        }
    }

    /**
     * 保留 ID 列表的顺序和空数组，逐项输出十进制字符串。
     */
    private static final class IdListSerializer extends ValueSerializer<Object> {

        /**
         * 在响应边界处理精度，业务层沿用数据库主键类型。
         *
         * @param ids 已选中的主键列表
         * @param generator 当前 JSON 输出流
         * @param context 序列化上下文
         */
        @Override
        public void serialize(Object ids, JsonGenerator generator, SerializationContext context) {
            generator.writeStartArray();
            for (Object id : (List<?>) ids) {
                if (id == null) {
                    generator.writeNull();
                } else {
                    generator.writeString(id.toString());
                }
            }
            generator.writeEndArray();
        }
    }

    /**
     * 只转换接口响应中的大整数，避免影响 Redis 会话、审计快照及数据库 JSON 的数值类型。
     */
    private static final class ResponseNumberModifier extends ValueSerializerModifier {

        /**
         * ID、计数和字节数按十进制字符串返回，页码、每页条数和音频时长仍为数值。
         *
         * @param config 序列化配置
         * @param bean 当前对象的类型信息
         * @param properties 已完成字段名映射的属性
         * @return 设置了输出格式的属性列表
         */
        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription.Supplier bean,
                                                         List<BeanPropertyWriter> properties) {
            // 1. 分类和标签沿用直接返回实体的接口。其他业务只处理 VO 和分页对象。
            Class<?> type = bean.getBeanClass();
            if (!type.getName().startsWith("com.xuan.vo.")
                    && type != BlogCategory.class && type != BlogTag.class && !Page.class.isAssignableFrom(type)) {
                return properties;
            }

            // 2. 仅处理约定的数值字段，避免改变同名字符串或嵌套对象的序列化方式。
            for (BeanPropertyWriter property : properties) {
                String name = property.getName();
                Class<?> numberType = property.getType().getRawClass();
                if (numberType == List.class && name.endsWith("Ids")
                        && property.getType().getContentType().hasRawClass(Long.class)) {
                    property.assignSerializer(new IdListSerializer());
                    continue;
                }
                if (numberType != Long.class && numberType != long.class && numberType != BigInteger.class) {
                    continue;
                }
                if (name.equals("id") || name.endsWith("Id") || name.endsWith("Count") || name.endsWith("Bytes")
                        || name.equals("total") || name.equals("totalPages") || name.equals("totalViews")) {
                    property.assignSerializer(ToStringSerializer.instance);
                }
            }
            return properties;
        }
    }
}
