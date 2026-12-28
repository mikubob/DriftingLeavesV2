package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 站点表单共用的字段校验，避免反序列化时把小数截断或把数字转成文本。
 */
public abstract class SiteFormDTO {

    /**
     * 按原样接收文本，正文和可空字段保留提交值。
     *
     * @param value 提交的字段值
     * @return 文本或 null
     */
    protected static String text(Object value) {
        if (value != null && !(value instanceof String)) {
            throw new IllegalArgumentException("请提交文本");
        }
        return (String) value;
    }

    /**
     * 只接受 JSON 整数。
     *
     * @param value 排序值、状态或类型
     * @return 校验后的整数
     */
    protected static Integer integer(Object value) {
        if (!(value instanceof Integer number)) {
            throw new IllegalArgumentException("请提交整数");
        }
        return number;
    }

    /**
     * 严格检查日历日期，避免把不存在的日期改成月末。
     *
     * @param value 日期字符串，允许为空
     * @return 数据库可保存的日期或 null
     */
    public static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        String raw = text(value);
        if (raw.matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}")) {
            try {
                return LocalDate.parse(raw);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("日期不存在");
            }
        }
        throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd");
    }

    /**
     * 拒绝表单以外的字段。
     *
     * @param field 未声明的字段名
     * @param value 提交的字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
