package com.xuan.service.site.impl;

import com.xuan.config.TimeConfig;
import com.xuan.vo.site.SiteVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 站点配置中的建站日期按 ISO 日期入库，接口调整展示格式后仍能读取已有配置。
 */
@Component
@RequiredArgsConstructor
public class SiteConfigJson {

    private final JsonMapper jsonMapper;
    private final TimeConfig.Formats apiTimeFormats;

    /**
     * 日期按接口格式校验，另存一份入库数据，保留请求原值供审计使用。
     *
     * @param value 已核对字段范围的配置对象
     * @return 可写入配置表的 JSON
     */
    public String write(Map<String, Object> value) {
        Object startDate = value.get("startDate");
        if (startDate == null) {
            return jsonMapper.writeValueAsString(value);
        }
        if (!(startDate instanceof String text)) {
            throw new IllegalArgumentException("建站日期必须为日期文本");
        }
        Map<String, Object> stored = new LinkedHashMap<>(value);
        try {
            stored.put("startDate", apiTimeFormats.parseDate(text).toString());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("请填写有效的建站日期");
        }
        return jsonMapper.writeValueAsString(stored);
    }

    /**
     * 还原后台配置，互动策略和未设置建站日期的资料原样返回。
     *
     * @param json 数据库配置内容
     * @return 按当前接口格式展示的配置对象
     */
    public Map<String, Object> read(String json) {
        Map<String, Object> value = jsonMapper.readValue(json, new TypeReference<>() {});
        if (value.get("startDate") instanceof String date) {
            value.put("startDate", LocalDate.parse(date).format(apiTimeFormats.getDate()));
        }
        return value;
    }

    /**
     * 公开入口只展示站点设置中允许公开的字段。
     *
     * @param json 已启用公开展示的站点资料
     * @return 与后台日期格式一致的公开设置
     */
    public SiteVO.Settings readSettings(String json) {
        return jsonMapper.convertValue(read(json), SiteVO.Settings.class);
    }
}
