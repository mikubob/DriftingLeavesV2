package com.xuan.dto.site;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 公开简历经历分页查询参数。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PublicExperienceQueryDTO extends PageQueryDTO {

    /**
     * 经历类型，0 教育、1 工作或实习、2 项目，不传时查询全部类型。
     */
    @Min(0)
    @Max(2)
    private Integer experienceType;
}
