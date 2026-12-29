package com.xuan.vo.system;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 返回日志筛选所需的类型码和中文名称。
 */
@Data
@AllArgsConstructor
public class LogTypeVO {

    /**
     * 操作类型码
     */
    private String code;

    /**
     * 中文名称
     */
    private String label;
}
