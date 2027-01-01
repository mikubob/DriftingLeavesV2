package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 订阅邮件投递设置
 */
@Data
public class SubscriptionDeliveryDTO {

    // 管理员暂停投递，1 暂停，0 恢复
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isDisabled;
}
