package com.xuan.dto.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 分页查询公共参数。
 */
@Data
@SuperBuilder
@NoArgsConstructor
public class PageQueryDTO {

    /**
     * 当前页码，默认查询第一页。
     */
    @NotNull
    @Min(1)
    @Max(100000)
    @Builder.Default
    private Integer page = 1;

    /**
     * 每页条数，默认 10 条。
     */
    @NotNull
    @Min(1)
    @Max(100)
    @Builder.Default
    private Integer pageSize = 10;
}
