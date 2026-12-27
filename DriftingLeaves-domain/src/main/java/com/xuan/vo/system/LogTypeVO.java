package com.xuan.vo.system;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 操作类型视图类 - 返回日志筛选所需的类型码和中文名称。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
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
