package com.xuan.dto.stats;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 工作台待审预览，一次查询评论或留言中的一种。
 */
@Data
public class ReviewQueueQueryDTO {

    /**
     * 待审对象类型，comment 评论，message 留言
     */
    @NotNull
    @Pattern(regexp = "comment|message")
    private String kind;

    /**
     * 待审列表页码，从 1 开始
     */
    @NotNull
    @Min(1)
    @Max(100000)
    private Integer page = 1;

    /**
     * 每页预览数，默认 20，最多 50
     */
    @NotNull
    @Min(1)
    @Max(50)
    private Integer pageSize = 20;
}
