package com.xuan.dto.site;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 公开经历查询参数类 - 按经历类型分页查询简历中的公开记录。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PublicExperienceQueryDTO extends PageQueryDTO {

    /**
     * 经历类型，0教育、1工作或实习、2项目，不传时查询全部类型
     */
    @Min(0)
    @Max(2)
    private Integer experienceType;
}
