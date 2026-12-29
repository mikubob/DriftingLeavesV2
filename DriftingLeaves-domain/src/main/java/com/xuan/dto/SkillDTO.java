package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 简历技能保存参数。
 */
@Getter
@RequiredArgsConstructor(onConstructor_ = @JsonCreator)
public class SkillDTO {

    /**
     * 技能名称
     */
    @NotBlank
    @Size(max = 64)
    private final String name;

    /**
     * 技能说明
     */
    @JsonProperty(required = true)
    @Size(max = 500)
    private final String description;

    /**
     * 图标键或展示图
     */
    @JsonProperty(required = true)
    @Size(max = 2048)
    private final String icon;

    /**
     * 排序值
     */
    @NotNull
    private final Integer sortOrder;

    /**
     * 展示状态，0 隐藏，1 展示
     */
    @NotNull
    @Min(0)
    @Max(1)
    private final Integer status;
}
