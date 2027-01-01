package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/**
 * 业务排序项
 */
@Data
public class OrderItemDTO {

    // 业务 ID
    @NotNull
    @Positive
    private Long id;

    // 显示顺序，数值越小越靠前
    @NotNull
    private Integer orderNum;
}
