package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Map;

/**
 * 站点配置保存参数。
 */
@Getter
@RequiredArgsConstructor(onConstructor_ = @JsonCreator)
public class ConfigDTO {

    /**
     * 配置内容
     */
    @NotNull
    private final Map<String, Object> configValue;

    /**
     * 配置说明
     */
    @JsonProperty(required = true)
    @Size(max = 255)
    private final String description;

    /**
     * 公开标记，0 仅后台可见，1 允许前台读取，互动策略只能为 0
     */
    @NotNull
    @Min(0)
    @Max(1)
    private final Integer isPublic;
}
