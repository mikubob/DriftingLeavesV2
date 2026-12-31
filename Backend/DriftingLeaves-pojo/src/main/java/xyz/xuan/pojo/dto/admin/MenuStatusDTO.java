package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 菜单启停参数
 */
@Data
public class MenuStatusDTO {

    // 菜单状态，0 启用，1 禁用
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isDisable;
}
