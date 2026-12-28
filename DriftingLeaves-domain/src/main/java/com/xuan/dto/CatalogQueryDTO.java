package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 社交链接和技能筛选参数。
 */
@Data
public class CatalogQueryDTO {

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
     * 去掉关键词首尾空白。
     *
     * @param keyword 输入的关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
