package com.xuan.dto.site;

import com.xuan.dto.BatchIdsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 友链审核参数类，为本次选中的全部记录指定统一状态。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LinkStatusDTO extends BatchIdsDTO {

    /**
     * 目标状态，0 待审、1 展示、2 驳回或下架
     */
    @NotNull
    @Min(0)
    @Max(2)
    private Integer status;
}
