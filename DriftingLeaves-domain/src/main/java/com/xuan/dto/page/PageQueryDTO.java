package com.xuan.dto.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 分页查询公共参数，支持按关键词筛选。
 */
@Data
@SuperBuilder
@NoArgsConstructor
public abstract class PageQueryDTO {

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

    /**
     * 查询关键词，去除首尾空白后校验长度。
     */
    @Size(min = 1, max = 100)
    private String keyword;

    /**
     * 设置查询关键词。
     *
     * @param keyword 查询关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
