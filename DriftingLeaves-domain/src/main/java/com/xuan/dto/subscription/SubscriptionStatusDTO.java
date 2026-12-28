package com.xuan.dto.subscription;

import com.xuan.dto.BatchIdsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订阅状态，1 激活、2 退订。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SubscriptionStatusDTO extends BatchIdsDTO {

    /**
     * 订阅状态，1 激活、2 退订
     */
    @NotNull
    @Min(1)
    @Max(2)
    private Integer status;
}
