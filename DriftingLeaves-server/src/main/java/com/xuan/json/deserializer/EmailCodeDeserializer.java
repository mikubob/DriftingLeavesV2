package com.xuan.json.deserializer;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * 非文本验证码按无效码处理，不能把数字转换成可用的六位字符串。
 */
public final class EmailCodeDeserializer extends ValueDeserializer<String> {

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
