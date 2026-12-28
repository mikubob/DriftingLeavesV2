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
public class ExperienceDTO {

    /**
     * 经历类型，0 教育，1 工作或实习，2 项目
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
     * 展示状态，0 隐藏，1 展示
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
            @JsonProperty(value = "experienceType", required = true) Integer experienceType,
            @JsonProperty(value = "title", required = true) String title,
            @JsonProperty(value = "subtitle", required = true) String subtitle,
            @JsonProperty(value = "logoUrl", required = true) String logoUrl,
            @JsonProperty(value = "content", required = true) String content,
            @JsonProperty(value = "startDate", required = true) LocalDate startDate,
            @JsonProperty(value = "endDate", required = true) LocalDate endDate,
            @JsonProperty(value = "sortOrder", required = true) Integer sortOrder,
            @JsonProperty(value = "status", required = true) Integer status) {
        this.experienceType = experienceType;
        this.title = title;
        this.subtitle = subtitle;
        this.logoUrl = logoUrl;
        this.content = content;
        this.startDate = startDate;
        this.endDate = endDate;
        this.sortOrder = sortOrder;
        this.status = status;
    }
}
