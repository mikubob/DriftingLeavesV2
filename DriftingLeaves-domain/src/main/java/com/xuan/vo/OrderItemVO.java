package com.xuan.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 完整排序列表中的一项，只返回拖动排序需要的字段。
 */
@Data
@AllArgsConstructor
public class OrderItemVO {

    /**
     * 记录 ID
     */
    private Long id;

    /**
     * 展示名称
     */
    private String label;

    /**
     * 当前排序值
     */
    private Integer sortOrder;
}
