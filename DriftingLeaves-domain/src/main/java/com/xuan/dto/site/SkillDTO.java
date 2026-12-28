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
public class SkillDTO extends SiteFormDTO {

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
     * 展示状态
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
            @JsonProperty(value = "name", required = true) Object name,
            @JsonProperty(value = "description", required = true) Object description,
            @JsonProperty(value = "icon", required = true) Object icon,
            @JsonProperty(value = "sortOrder", required = true) Object sortOrder,
            @JsonProperty(value = "status", required = true) Object status) {
        this.name = text(name);
        this.description = text(description);
        this.icon = text(icon);
        this.sortOrder = integer(sortOrder);
        this.status = integer(status);
    }
}
