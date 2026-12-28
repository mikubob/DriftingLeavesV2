package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.time.LocalDate;

/**
 * 简历经历保存参数。
 */
@Getter
public class ExperienceDTO extends SiteFormDTO {

    /**
     * 经历类型
     */
    @NotNull
    @Min(0)
    @Max(2)
    private final Integer experienceType;

    /**
     * 经历标题
     */
    @NotBlank
    @Size(max = 200)
    private final String title;

    /**
     * 经历副标题
     */
    @Size(max = 200)
    private final String subtitle;

    /**
     * 标志图地址
     */
    @Size(max = 2048)
    private final String logoUrl;

    /**
     * Markdown 原文
     */
    @NotBlank
    private final String content;

    /**
     * 开始日期
     */
    @NotNull
    private final LocalDate startDate;

    /**
     * 结束日期，至今填 null
     */
    private final LocalDate endDate;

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
     * 接收简历经历表单，校验字段类型。
     *
     * @param experienceType 经历类型
     * @param title 经历标题
     * @param subtitle 经历副标题
     * @param logoUrl 标志图地址
     * @param content Markdown 原文
     * @param startDate 开始日期
     * @param endDate 结束日期，至今填 null
     * @param sortOrder 排序值
     * @param status 展示状态
     */
    @JsonCreator
    public ExperienceDTO(
            @JsonProperty(value = "experienceType", required = true) Object experienceType,
            @JsonProperty(value = "title", required = true) Object title,
            @JsonProperty(value = "subtitle", required = true) Object subtitle,
            @JsonProperty(value = "logoUrl", required = true) Object logoUrl,
            @JsonProperty(value = "content", required = true) Object content,
            @JsonProperty(value = "startDate", required = true) Object startDate,
            @JsonProperty(value = "endDate", required = true) Object endDate,
            @JsonProperty(value = "sortOrder", required = true) Object sortOrder,
            @JsonProperty(value = "status", required = true) Object status) {
        this.experienceType = integer(experienceType);
        this.title = text(title);
        this.subtitle = text(subtitle);
        this.logoUrl = text(logoUrl);
        this.content = text(content);
        this.startDate = date(startDate);
        this.endDate = date(endDate);
        this.sortOrder = integer(sortOrder);
        this.status = integer(status);
    }
}
