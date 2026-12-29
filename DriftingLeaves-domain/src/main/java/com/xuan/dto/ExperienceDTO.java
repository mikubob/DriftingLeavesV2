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

import java.time.LocalDate;

/**
 * 简历经历保存参数。
 */
@Getter
@RequiredArgsConstructor(onConstructor_ = @JsonCreator)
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
    @JsonProperty(required = true)
    @Size(max = 200)
    private final String subtitle;

    /**
     * 标志图地址
     */
    @JsonProperty(required = true)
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
    @JsonProperty(required = true)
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
}
