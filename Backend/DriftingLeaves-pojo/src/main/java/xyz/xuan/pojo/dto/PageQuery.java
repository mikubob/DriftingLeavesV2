package xyz.xuan.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 公共分页查询参数
 */
@Data
public class PageQuery {

    // 每页最多返回的记录数
    public static final long MAX_PAGE_SIZE = 100L;

    // 页码，从 1 开始
    @NotNull
    @Min(1)
    private Integer pageNum = 1;

    // 每页条数，默认 10 条
    @NotNull
    @Min(1)
    @Max(MAX_PAGE_SIZE)
    private Integer pageSize = 10;
}
