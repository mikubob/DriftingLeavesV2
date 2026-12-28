package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 后台简历经历视图。
 */
@Data
public class ExperienceVO {

    /**
     * 简历经历 ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long experienceId;

    /**
     * 经历类型
     */
    private Integer experienceType;

    /**
     * 经历标题
     */
    private String title;

    /**
     * 经历副标题
     */
    private String subtitle;

    /**
     * 标志图地址
     */
    private String logoUrl;

    /**
     * Markdown 原文
     */
    private String content;

    /**
     * 开始日期
     */
    private LocalDate startDate;

    /**
     * 结束日期，至今填 null
     */
    private LocalDate endDate;

    /**
     * 排序值
     */
    private Integer sortOrder;

    /**
     * 展示状态
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
