package com.xuan.dto.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 分页查询参数类 - 统一页码和每页条数的默认值及取值范围。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
public class PageQueryDTO {

    /**
     * 当前页码，从1开始，默认值为1
     */
    @NotNull
    @Min(1)
    @Max(100000)
    @Builder.Default
    private Integer page = 1;

    /**
     * 每页条数，默认10条，最多100条
     */
    @NotNull
    @Min(1)
    @Max(100)
    @Builder.Default
    private Integer pageSize = 10;
}
