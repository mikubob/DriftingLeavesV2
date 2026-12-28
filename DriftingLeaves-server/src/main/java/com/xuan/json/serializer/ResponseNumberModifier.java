package com.xuan.json.serializer;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigInteger;
import java.util.List;

/**
 * 只转换接口响应中的大整数，避免影响 Redis 会话、审计快照及数据库 JSON 的数值类型。
 */
public final class ResponseNumberModifier extends ValueSerializerModifier {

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
        // 1. 仅处理对外返回的 VO 和分页对象，内部模型维持原始类型。
        Class<?> type = bean.getBeanClass();
        if (!type.getName().startsWith("com.xuan.vo.") && !Page.class.isAssignableFrom(type)) {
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
