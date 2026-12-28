package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

/**
 * 简历技能保存参数。
 */
@Getter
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
    @Size(max = 500)
    private final String description;

    /**
     * 图标键或展示图
     */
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

    /**
     * 接收简历技能表单，校验字段类型。
     *
     * @param name 技能名称
     * @param description 技能说明
     * @param icon 图标键或展示图
     * @param sortOrder 排序值
     * @param status 展示状态
     */
    @JsonCreator
    public SkillDTO(
            @JsonProperty(value = "name", required = true) String name,
            @JsonProperty(value = "description", required = true) String description,
            @JsonProperty(value = "icon", required = true) String icon,
            @JsonProperty(value = "sortOrder", required = true) Integer sortOrder,
            @JsonProperty(value = "status", required = true) Integer status) {
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.sortOrder = sortOrder;
        this.status = status;
    }
}
