package com.xuan.result;

import java.util.List;

/** 分页响应。总记录数和总页数按接口约定使用十进制字符串。 */
public record PageResult<T>(int page, int pageSize, String total, String totalPages, List<T> records) {
}
