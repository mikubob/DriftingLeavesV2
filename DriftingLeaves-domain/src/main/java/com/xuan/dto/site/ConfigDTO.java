package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.util.Map;

/**
 * 站点配置保存参数。
 */
@Getter
public class ConfigDTO {

    /**
     * 配置内容
     */
    @NotNull
    private final Map<String, Object> configValue;

    /**
     * 配置说明
     */
    @Size(max = 255)
    private final String description;

    /**
     * 公开标记，0 仅后台可见，1 允许前台读取，互动策略只能为 0
     */
    @NotNull
    @Min(0)
    @Max(1)
    private final Integer isPublic;

    /**
     * 接收站点配置表单，校验字段类型。
     *
     * @param configValue 配置内容
     * @param description 配置说明
     * @param isPublic 公开标记
     */
    @JsonCreator
    public ConfigDTO(
            @JsonProperty(value = "configValue", required = true) Map<String, Object> configValue,
            @JsonProperty(value = "description", required = true) String description,
            @JsonProperty(value = "isPublic", required = true) Integer isPublic) {
        this.configValue = configValue;
        this.description = description;
        this.isPublic = isPublic;
    }
}
