package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 后台启停参数
 */
@Data
public class StatusDTO {

    // 启用状态，1 启用，0 禁用
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;
}
