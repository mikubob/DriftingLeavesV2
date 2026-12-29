package com.xuan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文章、审核和订阅批量操作，状态只接受 1 或 2。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BatchStatusDTO extends BatchIdsDTO {

    /**
     * 1 发布、通过或激活，2 下架、驳回或退订
     */
    @NotNull
    @Min(1)
    @Max(2)
    private Integer status;
}
