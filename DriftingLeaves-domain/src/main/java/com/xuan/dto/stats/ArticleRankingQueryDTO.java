package com.xuan.dto.stats;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文章排行只接受日期和条数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleRankingQueryDTO extends StatsDateQueryDTO {

    /**
     * 文章排行条数，默认 10，最多 100
     */
    @NotNull
    @Min(1)
    @Max(100)
    private Integer limit = 10;
}
