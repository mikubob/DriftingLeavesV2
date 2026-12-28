package com.xuan.json.serializer;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

import java.util.List;

/**
 * 保留 ID 列表的顺序和空数组，逐项输出十进制字符串。
 */
final class IdListSerializer extends ValueSerializer<Object> {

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
