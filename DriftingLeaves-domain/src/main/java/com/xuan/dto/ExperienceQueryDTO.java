package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 简历经历筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ExperienceQueryDTO extends CatalogPageQueryDTO {

    /**
     * 0 教育、1 工作或实习、2 项目
     */
    @Min(0)
    @Max(2)
    private Integer experienceType;
}
