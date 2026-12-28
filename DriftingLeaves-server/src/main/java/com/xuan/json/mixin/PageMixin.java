package com.xuan.json.mixin;

import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 映射分页响应字段，记录总数和总页数按十进制字符串输出。
 */
@JsonIncludeProperties({"page", "pageSize", "total", "totalPages", "records"})
public interface PageMixin {

    /**
     * 将当前页码映射为 page。
     *
     * @return 当前页码
     */
    @JsonProperty("page")
    long getCurrent();

    /**
     * 将每页条数映射为 pageSize。
     *
     * @return 每页条数
     */
    @JsonProperty("pageSize")
    long getSize();

    /**
     * 读取符合条件的记录总数。
     *
     * @return 记录总数
     */
    long getTotal();

    /**
     * 将分页结果的总页数映射为 totalPages。
     *
     * @return 总页数
     */
    @JsonProperty("totalPages")
    long getPages();
}
