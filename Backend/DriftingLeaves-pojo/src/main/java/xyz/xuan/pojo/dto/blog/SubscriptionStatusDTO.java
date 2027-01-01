package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 本人订阅状态
 */
@Data
public class SubscriptionStatusDTO {

    // 订阅状态，1 恢复，0 退订
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isSubscribed;
}
