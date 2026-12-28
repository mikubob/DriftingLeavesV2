package com.xuan.json.deserializer;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.time.DateTimeException;
import java.util.function.Function;

/**
 * 只接受格式正确的时间文本，避免数字、数组或空串被隐式转换。
 */
@RequiredArgsConstructor
public final class TimeDeserializer<T> extends ValueDeserializer<T> {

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
