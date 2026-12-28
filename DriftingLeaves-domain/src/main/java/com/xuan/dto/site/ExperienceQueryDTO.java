package com.xuan.dto.site;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 简历经历筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ExperienceQueryDTO extends PageQueryDTO {

    /**
     * 精确匹配的记录 ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String id;

    /**
     * 按名称或标题查找的关键词
     */
    @Size(min = 1, max = 100)
    private String keyword;

    /**
     * 展示状态，0 隐藏、1 展示
     */
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 0 教育、1 工作或实习、2 项目
     */
    @Min(0)
    @Max(2)
    private Integer experienceType;

    /**
     * 去掉关键词首尾空白。
     *
     * @param keyword 输入的关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
