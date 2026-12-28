package com.xuan.dto.subscription;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按订阅、账号、邮箱和状态筛选后台订阅。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SubscriptionQueryDTO extends PageQueryDTO {

    /**
     * 精确查询的订阅记录 ID
     */
    private Long id;

    /**
     * 订阅账号 ID
     */
    private Long userId;

    /**
     * 订阅邮箱筛选条件
     */
    @Size(min = 1, max = 254)
    private String email;

    /**
     * 订阅状态，0 待验证，1 已订阅，2 已退订
     */
    @Min(0)
    @Max(2)
    private Integer status;
}
