package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 友链筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LinkQueryDTO extends KeywordPageQueryDTO {

    /**
     * 精确匹配的记录 ID
     */
    private Long id;

    /**
     * 审核状态，0 待审、1 展示、2 驳回或下架
     */
    @Min(0)
    @Max(2)
    private Integer status;

    /**
     * 记录最初的创建来源
     */
    @Pattern(regexp = "ADMIN|APPLICATION")
    private String source;

    /**
     * 当前绑定的账号 ID
     */
    private Long applicantId;
}
