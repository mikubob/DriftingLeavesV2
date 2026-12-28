package com.xuan.dto.stats;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 访问概览、趋势和省份分布可按站点筛选。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class StatsQueryDTO extends StatsDateQueryDTO {

    /**
     * 站点编码，blog 博客，home 首页，cv 简历，省略时统计全站
     */
    @Pattern(regexp = "blog|home|cv")
    private String siteCode;
}
