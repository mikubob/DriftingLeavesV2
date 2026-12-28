package com.xuan.vo.site;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

/**
 * 展示简历经历的起止日期、图标和正文。
 */
@Data
@Builder
public class PublicExperienceVO {

    /**
     * 经历 ID
     */
    private Long experienceId;

    /**
     * 经历类型，0教育、1工作或实习、2项目
     */
    private Integer experienceType;

    /**
     * 学校、公司或项目名称
     */
    private String title;

    /**
     * 专业、职位或项目角色
     */
    private String subtitle;

    /**
     * 校徽、公司或项目图标地址
     */
    private String logoUrl;

    /**
     * 经过安全过滤的 HTML 正文
     */
    private String htmlContent;

    /**
     * 开始日期
     */
    private LocalDate startDate;

    /**
     * 结束日期，为空表示至今
     */
    private LocalDate endDate;

    /**
     * 展示顺序
     */
    private Integer sortOrder;
}
