package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * <p>
 * 操作日志详情视图类 - 补充可展示的操作参数，选中的目标和数量只在参数中展示。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonIgnoreProperties("selectedCount")
public class LogDetailVO extends LogVO {

    /**
     * 允许展示的操作参数，没有可展示字段时返回空对象
     */
    private Map<String, Object> operationData;
}
